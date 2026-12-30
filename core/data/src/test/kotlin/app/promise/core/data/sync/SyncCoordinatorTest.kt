package app.promise.core.data.sync

import app.promise.core.data.auth.AuthState
import app.promise.core.data.auth.AuthUser
import app.promise.core.data.fakes.FakeAuthRepository
import app.promise.core.data.fakes.FakeCloudSyncRemoteDataSource
import app.promise.core.data.fakes.FakeDayClock
import app.promise.core.data.fakes.FakeGamificationStateDao
import app.promise.core.data.fakes.FakeProjectDao
import app.promise.core.data.fakes.FakeRoutineDao
import app.promise.core.data.fakes.FakeStudyDao
import app.promise.core.data.fakes.FakeSyncOutboxDao
import app.promise.core.data.fakes.FakeTestModeClockController
import app.promise.core.data.fakes.FakeTodayTaskDao
import app.promise.core.data.fakes.FakeXpLedgerDao
import app.promise.core.data.fakes.ImmediateTransactionRunner
import app.promise.core.data.local.entity.ProjectEntity
import app.promise.core.data.local.entity.TodayTaskEntity
import app.promise.core.data.local.entity.UserPreferencesEntity
import app.promise.core.data.local.entity.XpEventEntity
import app.promise.core.data.local.mapper.PromiseJson
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

class SyncCoordinatorTest {
    private lateinit var auth: FakeAuthRepository
    private lateinit var remote: FakeCloudSyncRemoteDataSource
    private lateinit var clock: FakeDayClock
    private lateinit var todayDao: FakeTodayTaskDao
    private lateinit var projectDao: FakeProjectDao
    private lateinit var studyDao: FakeStudyDao
    private lateinit var routineDao: FakeRoutineDao
    private lateinit var xpDao: FakeXpLedgerDao
    private lateinit var stateDao: FakeGamificationStateDao
    private lateinit var outboxDao: FakeSyncOutboxDao
    private lateinit var testModeClock: FakeTestModeClockController
    private lateinit var coordinator: SyncCoordinator

    private val signedInUser = AuthUser("uid_1", "me@promise.app", "Me", null)

    @Before
    fun setup() {
        auth = FakeAuthRepository(AuthState.SignedOut)
        remote = FakeCloudSyncRemoteDataSource(available = true)
        clock = FakeDayClock(Instant.parse("2026-12-27T12:00:00Z"))
        todayDao = FakeTodayTaskDao()
        projectDao = FakeProjectDao()
        studyDao = FakeStudyDao()
        routineDao = FakeRoutineDao()
        xpDao = FakeXpLedgerDao()
        stateDao = FakeGamificationStateDao()
        outboxDao = FakeSyncOutboxDao()
        testModeClock = FakeTestModeClockController()

        coordinator = SyncCoordinator(
            authRepository = auth,
            remoteDataSource = remote,
            transactionRunner = ImmediateTransactionRunner(),
            dayClock = clock,
            todayTaskDao = todayDao,
            projectDao = projectDao,
            studyDao = studyDao,
            routineDao = routineDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            testModeClockController = testModeClock,
        )
    }

    @Test
    fun `signed out or unavailable remote degrades cleanly to SkippedLocalOnly`() = runTest {
        assertThat(coordinator.syncNow()).isEqualTo(SyncRunOutcome.SkippedLocalOnly)
        assertThat(coordinator.syncStatus.value).isEqualTo(SyncStatus.LocalOnly)

        auth.setState(AuthState.SignedIn(signedInUser))
        remote.available = false
        assertThat(coordinator.syncNow()).isEqualTo(SyncRunOutcome.SkippedLocalOnly)
        assertThat(coordinator.syncStatus.value).isEqualTo(SyncStatus.LocalOnly)
    }

    @Test
    fun `syncNow hard-blocks Firestore sync while QA Test Mode is enabled`() = runTest {
        auth.setState(AuthState.SignedIn(signedInUser))
        testModeClock.setTestModeEnabled(true)

        val task = TodayTaskEntity("t_qa", "2026-12-27", "QA Task", "SIGNAL", "MANUAL", null, false, null, updatedAtEpochMs = 1_000L)
        outboxDao.enqueue(
            SyncCoordinator.outboxUpsert(SyncCollections.TODAY_TASKS, task.id, PromiseJson.instance.encodeToString(task), 1_000L),
        )

        assertThat(coordinator.syncNow()).isEqualTo(SyncRunOutcome.SkippedLocalOnly)
        assertThat(coordinator.syncStatus.value).isEqualTo(SyncStatus.LocalOnly)
        assertThat(remote.store).isEmpty()
        assertThat(outboxDao.getPendingCount()).isEqualTo(1)
    }

    @Test
    fun `syncNow drains outbox to remote clears outbox and advances lastSyncEpochMs`() = runTest {
        auth.setState(AuthState.SignedIn(signedInUser))
        val task = TodayTaskEntity("t1", "2026-12-27", "Offline Task", "SIGNAL", "MANUAL", null, false, null, updatedAtEpochMs = 1_000L)
        todayDao.upsert(task)
        outboxDao.enqueue(
            SyncCoordinator.outboxUpsert(SyncCollections.TODAY_TASKS, task.id, PromiseJson.instance.encodeToString(task), 1_000L),
        )

        val outcome = coordinator.syncNow() as SyncRunOutcome.Success
        assertThat(outcome.pushedCount).isEqualTo(1)
        assertThat(outboxDao.getPendingCount()).isEqualTo(0)
        assertThat(remote.store["uid_1/${SyncCollections.TODAY_TASKS}"]?.containsKey("t1")).isTrue()
        assertThat(stateDao.getPreferences()?.lastSyncEpochMs).isEqualTo(clock.nowInstant().toEpochMilli())
        assertThat(coordinator.syncStatus.value).isEqualTo(SyncStatus.Idle(clock.nowInstant().toEpochMilli()))
    }

    @Test
    fun `two-way sync pulls remote XP events union and enforces monotonic Project clearBonusAwarded`() = runTest {
        auth.setState(AuthState.SignedIn(signedInUser))

        // Device A (local): already cleared project p1 + earned event e_local
        val localProj = ProjectEntity("p1", "Promise", 0xFF9178E6, null, clearBonusAwarded = true, createdAtEpochMs = 1L, updatedAtEpochMs = 100L)
        projectDao.upsertProject(localProj)
        val localXp = XpEventEntity("e_local", "2026-12-27", 100L, "EARN", "SIGNAL_TASK", "today_task:1", 80, 0, 80)
        xpDao.insertAll(listOf(localXp))

        // Device B (remote): renamed project p1 later (updatedAt=500) with clearBonusAwarded=false, plus earned e_remote
        val remoteProj = localProj.copy(name = "Promise v1.0", clearBonusAwarded = false, updatedAtEpochMs = 500L)
        val remoteXp = XpEventEntity("e_remote", "2026-12-27", 200L, "EARN", "NOISE_TASK", "today_task:2", 15, 0, 15)
        remote.pushDocuments(
            "uid_1",
            listOf(
                RemoteSyncDocument(SyncCollections.PROJECTS, "p1", PromiseJson.instance.encodeToString(remoteProj), 500L),
                RemoteSyncDocument(SyncCollections.XP_EVENTS, "e_remote", PromiseJson.instance.encodeToString(remoteXp), 200L),
            ),
        )

        val outcome = coordinator.syncNow() as SyncRunOutcome.Success
        assertThat(outcome.pulledCount).isEqualTo(2)

        val mergedProject = projectDao.getProjectById("p1")!!
        assertThat(mergedProject.name).isEqualTo("Promise v1.0")
        assertThat(mergedProject.clearBonusAwarded).isTrue() // monotonic anti-exploit guard!

        val mergedXp = xpDao.getAll()
        assertThat(mergedXp.map { it.id }).containsExactly("e_local", "e_remote").inOrder()
    }

    @Test
    fun `incremental pull applies 5-minute clock-skew overlap so slightly older remote writes are never missed`() = runTest {
        auth.setState(AuthState.SignedIn(signedInUser))
        val lastSyncMs = 1_000_000L
        stateDao.upsertPreferences(UserPreferencesEntity(lastSyncEpochMs = lastSyncMs))

        // Another device had a clock 2 minutes behind -> its write timestamp is lastSyncMs - 120_000ms
        val skewedWriteMs = lastSyncMs - 120_000L
        val skewedTask = TodayTaskEntity(
            id = "t_skew",
            logicalDate = "2026-12-27",
            title = "Clock Skew Task",
            kind = "SIGNAL",
            origin = "MANUAL",
            sourceId = null,
            isCompleted = false,
            completedAtEpochMs = null,
            updatedAtEpochMs = skewedWriteMs,
        )
        remote.pushDocuments(
            "uid_1",
            listOf(
                RemoteSyncDocument(
                    SyncCollections.TODAY_TASKS,
                    skewedTask.id,
                    PromiseJson.instance.encodeToString(skewedTask),
                    skewedWriteMs,
                ),
            ),
        )

        val outcome = coordinator.syncNow() as SyncRunOutcome.Success
        assertThat(outcome.pulledCount).isEqualTo(1)
        assertThat(todayDao.getById("t_skew")?.title).isEqualTo("Clock Skew Task")
    }

    @Test
    fun `transient network failure keeps outbox intact records retry attempt and recovers cleanly`() = runTest {
        auth.setState(AuthState.SignedIn(signedInUser))
        val task = TodayTaskEntity("t_retry", "2026-12-27", "Retry Me", "NOISE", "MANUAL", null, false, null, updatedAtEpochMs = 1_000L)
        outboxDao.enqueue(
            SyncCoordinator.outboxUpsert(SyncCollections.TODAY_TASKS, task.id, PromiseJson.instance.encodeToString(task), 1_000L),
        )
        remote.failNextPushWith = IOException("No network")

        val failed = coordinator.syncNow()
        assertThat(failed).isInstanceOf(SyncRunOutcome.TransientFailure::class.java)
        assertThat(outboxDao.getPendingCount()).isEqualTo(1)
        assertThat(outboxDao.getPending().single().attemptCount).isEqualTo(1)
        assertThat(coordinator.syncStatus.value).isInstanceOf(SyncStatus.Error::class.java)

        // Back online -> retry succeeds and clears outbox
        val recovered = coordinator.syncNow() as SyncRunOutcome.Success
        assertThat(recovered.pushedCount).isEqualTo(1)
        assertThat(outboxDao.getPendingCount()).isEqualTo(0)
        assertThat(coordinator.syncStatus.value).isInstanceOf(SyncStatus.Idle::class.java)
    }

    @Test
    fun `enqueueFullLocalBackup queues existing offline data for initial cloud upload`() = runTest {
        auth.setState(AuthState.SignedIn(signedInUser))
        todayDao.upsert(TodayTaskEntity("offline_1", "2026-12-27", "Pre-signin Task", "SIGNAL", "MANUAL", null, true, 500L, 500L))
        xpDao.insertAll(listOf(XpEventEntity("xp_1", "2026-12-27", 500L, "EARN", "SIGNAL_TASK", "today_task:offline_1", 80, 0, 80)))

        coordinator.enqueueFullLocalBackup()
        assertThat(outboxDao.getPendingCount()).isEqualTo(2)

        val outcome = coordinator.syncNow() as SyncRunOutcome.Success
        assertThat(outcome.pushedCount).isEqualTo(2)
        assertThat(remote.store["uid_1/${SyncCollections.TODAY_TASKS}"]?.containsKey("offline_1")).isTrue()
        assertThat(remote.store["uid_1/${SyncCollections.XP_EVENTS}"]?.containsKey("xp_1")).isTrue()
    }
}
