package app.promise.core.data.repository

import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.UserPreferencesEntity
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.local.mapper.UserPreferences
import app.promise.core.data.local.mapper.toActiveBooster
import app.promise.core.data.local.mapper.toClaimedAchievements
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.data.local.mapper.toEntity
import app.promise.core.data.local.mapper.toStreakState
import app.promise.core.data.sync.SyncCollections
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementProgress
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.quest.ChestOpenResult
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.quest.QuestEngine
import app.promise.core.domain.quest.QuestRerollResult
import app.promise.core.domain.quest.QuestTier
import app.promise.core.domain.quest.WeeklyQuestCycle
import app.promise.core.domain.rank.RankLadder
import app.promise.core.domain.rank.RankProgress
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

data class ProgressOverview(
    val rankProgress: RankProgress,
    val streakState: StreakState,
    val activeBooster: XpBooster?,
    val weeklyQuestCycle: WeeklyQuestCycle?,
    val achievements: List<AchievementProgress>,
)

data class OpenChestOutcome(
    val result: ChestOpenResult,
    val feedback: GamificationFeedback = GamificationFeedback.EMPTY,
)

interface ProgressRepository {
    fun observeProgressOverview(currentLogicalDate: LocalDate): Flow<ProgressOverview>
    suspend fun ensureWeeklyQuestsReady(logicalDate: LocalDate): WeeklyQuestCycle
    suspend fun rerollWeeklyQuest(tier: QuestTier, random: Random = Random.Default): QuestRerollResult
    suspend fun openWeeklyRewardChest(random: Random = Random.Default): OpenChestOutcome
}

interface PreferencesRepository {
    fun observePreferences(): Flow<UserPreferences>
    suspend fun setHapticFeedback(enabled: Boolean)
    suspend fun setSoundEffects(enabled: Boolean)
}

@Singleton
class DefaultProgressRepository @Inject constructor(
    private val dayClock: DayClock,
    private val transactionRunner: TransactionRunner,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val sideEffects: GamificationSideEffectProcessor,
    private val syncScheduler: SyncScheduler,
    private val celebrationBus: CelebrationEventBus,
) : ProgressRepository {

    override fun observeProgressOverview(currentLogicalDate: LocalDate): Flow<ProgressOverview> {
        val anchorStr = dayClock.questWeekAnchorForDate(currentLogicalDate).toString()
        return combine(
            xpLedgerDao.observeAll(),
            gamificationStateDao.observeState(),
            gamificationStateDao.observeWeeklyQuestCycle(anchorStr),
        ) { xpEntities, stateEntity, questCycleEntity ->
            val totalXp = XpLedger.totalXp(xpEntities.map { it.toDomain() })
            val rankProgress = RankLadder.progressForXp(totalXp)
            val safeState = stateEntity ?: UserGamificationStateEntity()
            val streakState = safeState.toStreakState()
            val activeBooster = safeState.toActiveBooster()?.takeIf {
                it.isActiveAt(dayClock.nowInstant().toEpochMilli())
            }
            val stats = sideEffects.computeAchievementStats(safeState, currentLogicalDate)
            val achievements = AchievementEngine.evaluate(
                stats = stats,
                claimedLevels = safeState.toClaimedAchievements(),
            ).allAchievements

            ProgressOverview(
                rankProgress = rankProgress,
                streakState = streakState,
                activeBooster = activeBooster,
                weeklyQuestCycle = questCycleEntity?.toDomain(),
                achievements = achievements,
            )
        }
    }

    override suspend fun ensureWeeklyQuestsReady(logicalDate: LocalDate): WeeklyQuestCycle {
        val now = dayClock.nowInstant().toEpochMilli()
        val cycle = transactionRunner.runInTransaction {
            val entity = sideEffects.ensureCurrentWeeklyQuestCycle(logicalDate, now)
            sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = xpLedgerDao.getAll().map { it.toDomain() },
                primaryEvents = emptyList(),
                logicalDate = logicalDate,
                nowEpochMs = now,
            )
            gamificationStateDao.getWeeklyQuestCycle(entity.weekAnchorSaturday)?.toDomain()
                ?: entity.toDomain()
        }
        syncScheduler.requestImmediateSync()
        return cycle
    }

    override suspend fun rerollWeeklyQuest(tier: QuestTier, random: Random): QuestRerollResult {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val result = transactionRunner.runInTransaction {
            val cycleEntity = sideEffects.ensureCurrentWeeklyQuestCycle(today, now, random)
            val reroll = QuestEngine.rerollQuest(cycleEntity.toDomain(), tier, random)
            if (reroll is QuestRerollResult.Rerolled) {
                val updated = reroll.updatedCycle.toEntity(now)
                gamificationStateDao.upsertWeeklyQuestCycle(updated)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.WEEKLY_QUEST_CYCLES,
                        updated.weekAnchorSaturday,
                        PromiseJson.instance.encodeToString(updated),
                        now,
                    ),
                )
                sideEffects.commitEventsAndProcessSideEffects(
                    previousLedger = xpLedgerDao.getAll().map { it.toDomain() },
                    primaryEvents = emptyList(),
                    logicalDate = today,
                    nowEpochMs = now,
                )
                val freshCycle = gamificationStateDao.getWeeklyQuestCycle(updated.weekAnchorSaturday)?.toDomain()
                    ?: reroll.updatedCycle
                QuestRerollResult.Rerolled(
                    updatedCycle = freshCycle,
                    previousTemplate = reroll.previousTemplate,
                    newTemplate = reroll.newTemplate,
                )
            } else {
                reroll
            }
        }

        if (result is QuestRerollResult.Rerolled) syncScheduler.requestImmediateSync()
        return result
    }

    override suspend fun openWeeklyRewardChest(random: Random): OpenChestOutcome {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val outcome = transactionRunner.runInTransaction {
            val cycleEntity = sideEffects.ensureCurrentWeeklyQuestCycle(today, now, random)
            val stateEntity = gamificationStateDao.getState() ?: UserGamificationStateEntity()
            val streakState = stateEntity.toStreakState()

            val openResult = QuestEngine.openRewardChest(
                cycle = cycleEntity.toDomain(),
                currentMainFreezeWallet = streakState.mainFreezeWallet,
                nowEpochMs = now,
                random = random,
            )

            if (openResult !is ChestOpenResult.Opened) {
                return@runInTransaction OpenChestOutcome(result = openResult)
            }

            val updatedCycle = openResult.updatedCycle.toEntity(now)
            gamificationStateDao.upsertWeeklyQuestCycle(updatedCycle)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.WEEKLY_QUEST_CYCLES,
                    updatedCycle.weekAnchorSaturday,
                    PromiseJson.instance.encodeToString(updatedCycle),
                    now,
                ),
            )

            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val primaryEvents = when (val reward = openResult.reward) {
                is ChestReward.XpBonus -> {
                    XpLedger.planEarn(
                        existingEvents = previousLedger,
                        logicalDate = today,
                        timestampEpochMs = now,
                        source = XpSource.WEEKLY_CHEST,
                        referenceId = XpReference.weeklyChest(openResult.updatedCycle.weekAnchorSaturday),
                        baseXp = reward.xpAmount,
                        activeBooster = null,
                        isSuperStreakActiveForDay = false,
                    )
                }

                is ChestReward.MainFreeze -> {
                    val updatedState = streakState.copy(
                        mainFreezeWallet = reward.newWalletBalance,
                    ).toEntity(
                        booster = stateEntity.toActiveBooster(),
                        claimedAchievements = stateEntity.toClaimedAchievements(),
                        updatedAtEpochMs = now,
                    )
                    gamificationStateDao.upsertState(updatedState)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.GAMIFICATION_STATE,
                            updatedState.id,
                            PromiseJson.instance.encodeToString(updatedState),
                            now,
                        ),
                    )
                    emptyList()
                }

                is ChestReward.XpBooster2x -> {
                    val updatedState = streakState.toEntity(
                        booster = reward.booster,
                        claimedAchievements = stateEntity.toClaimedAchievements(),
                        updatedAtEpochMs = now,
                    )
                    gamificationStateDao.upsertState(updatedState)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.GAMIFICATION_STATE,
                            updatedState.id,
                            PromiseJson.instance.encodeToString(updatedState),
                            now,
                        ),
                    )
                    emptyList()
                }
            }

            // Enqueue chest reward reveal BEFORE side-effect Rank-Up so reveal order is always natural
            celebrationBus.enqueueChestOpened(openResult.reward)

            val feedback = sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = previousLedger,
                primaryEvents = primaryEvents,
                logicalDate = today,
                nowEpochMs = now,
            )

            OpenChestOutcome(result = openResult, feedback = feedback)
        }

        if (outcome.result is ChestOpenResult.Opened) syncScheduler.requestImmediateSync()
        return outcome
    }
}

@Singleton
class DefaultPreferencesRepository @Inject constructor(
    private val dayClock: DayClock,
    private val transactionRunner: TransactionRunner,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val syncScheduler: SyncScheduler,
) : PreferencesRepository {

    override fun observePreferences(): Flow<UserPreferences> =
        gamificationStateDao.observePreferences().map { it?.toDomain() ?: UserPreferences() }

    override suspend fun setHapticFeedback(enabled: Boolean) {
        updatePrefs { it.copy(hapticFeedbackEnabled = enabled) }
    }

    override suspend fun setSoundEffects(enabled: Boolean) {
        updatePrefs { it.copy(soundEffectsEnabled = enabled) }
    }

    private suspend fun updatePrefs(transform: (UserPreferencesEntity) -> UserPreferencesEntity) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val current = gamificationStateDao.getPreferences() ?: UserPreferencesEntity()
            val updated = transform(current).copy(updatedAtEpochMs = now)
            gamificationStateDao.upsertPreferences(updated)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.USER_PREFERENCES,
                    updated.id,
                    PromiseJson.instance.encodeToString(updated),
                    now,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
    }
}
