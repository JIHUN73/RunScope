package app.runscope.mobile

import androidx.test.core.app.ActivityScenario
import androidx.lifecycle.Lifecycle
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

class UsbScreenTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext
    private fun waitFor(label: String, timeout: Long = 8000, ready: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < until) {
            if (ready()) return
            SystemClock.sleep(200)
        }
        captureEmulatorDialog("timeout")
        error("Timed out waiting for $label")
    }

    private fun nodes(root: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(root)
        for (index in 0 until root.childCount) root.getChild(index)?.let { yieldAll(nodes(it)) }
    }
    private fun text(label: String, click: Boolean = false, scroll: Boolean = false, timeout: Long = 8000) {
        val started = SystemClock.elapsedRealtime()
        waitFor(label, timeout) {
            val root = inst.uiAutomation.rootInActiveWindow ?: return@waitFor false
            if (root.packageName?.toString() != app.packageName) return@waitFor false
            var node = nodes(root).firstOrNull {
                if (click) it.text?.toString() == label || it.contentDescription?.toString() == label
                else it.text?.toString()?.contains(label) == true || it.contentDescription?.toString()?.contains(label) == true
            } ?: run {
                if ((scroll || click) && SystemClock.elapsedRealtime() - started > 600) nodes(root).firstOrNull { it.isScrollable }
                    ?.performAction(if (scroll) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                return@waitFor false
            }
            if (!click) return@waitFor true
            while (!node.isClickable) node = node.parent ?: return@waitFor false
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    private fun modelReadyForCapture(activity: MainActivity): Boolean {
        var empty = false
        inst.runOnMainSync { empty = ViewModelProvider(activity)[RunViewModel::class.java].records?.isEmpty() == true }
        return empty
    }

    private fun capture(activity: MainActivity, name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureApp") != "true") return
        SystemClock.sleep(420)
        val view = activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        val done = java.util.concurrent.CountDownLatch(1)
        var result = -1
        inst.runOnMainSync {
            android.view.PixelCopy.request(activity.window, bitmap, {
                result = it
                done.countDown()
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        }
        check(done.await(4, java.util.concurrent.TimeUnit.SECONDS) && result == android.view.PixelCopy.SUCCESS)
        val folder = File(app.noBackupFilesDir, "checks")
        File(folder, "$name.png").outputStream().use {
            check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    // A full accessibility page scroll can skip the two captions above the photos.
    private fun centerComparison(activity: MainActivity) {
        val view = activity.window.decorView
        val started = SystemClock.uptimeMillis()
        val x = view.width * .5f
        fun touch(action: Int, progress: Float) {
            val event = android.view.MotionEvent.obtain(started, SystemClock.uptimeMillis(), action,
                x, view.height * (.72f - .45f * progress), 0)
            try { inst.sendPointerSync(event) } finally { event.recycle() }
        }
        touch(android.view.MotionEvent.ACTION_DOWN, 0f)
        for (i in 1..18) {
            SystemClock.sleep(20)
            touch(android.view.MotionEvent.ACTION_MOVE, i / 18f)
        }
        SystemClock.sleep(220)
        touch(android.view.MotionEvent.ACTION_UP, 1f)
        SystemClock.sleep(350)
    }

    private fun captureEmulatorDialog(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureDialogs") != "true") return
        if (android.os.Build.HARDWARE !in setOf("ranchu", "goldfish")) return
        SystemClock.sleep(600)
        check(inst.uiAutomation.rootInActiveWindow?.packageName?.toString() == app.packageName)
        val screen = checkNotNull(inst.uiAutomation.takeScreenshot())
        File(app.noBackupFilesDir, "checks/$name.png").outputStream().use {
            check(screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
        screen.recycle()
    }

    @Test fun wifiPairingScreen() {
        val input = File(app.noBackupFilesDir, "checks/wifi-input")
        assumeTrue(BuildConfig.USB_ANALYSIS && input.isFile)
        val code = input.readLines()[1]
        input.delete()
        val prefs = app.getSharedPreferences("display",0)
        val intro = prefs.getBoolean("introSeen",false)
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                if (!intro) text("시작하기",true,true)
                text("Wi-Fi",true,true)
                text("Wi-Fi로 PC 연결")
                waitFor("pair field") {
                    val root = inst.uiAutomation.rootInActiveWindow ?: return@waitFor false
                    if (root.packageName?.toString()!=app.packageName) return@waitFor false
                    val field = nodes(root).firstOrNull { it.isEditable } ?: return@waitFor false
                    field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,android.os.Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,code)
                    })
                }
                text("연결",true)
                text("PC 연결됨 · Wi-Fi",timeout=16000)
                text("영상 준비하기",true)
                text("갤러리에서 영상 선택")
                text("PC 연결됨 · Wi-Fi")
            }
        } finally {
            if (!intro) prefs.edit().remove("introSeen").commit()
        }
    }

    @Test fun openSavedReport() {
        assumeTrue(BuildConfig.USB_ANALYSIS && InstrumentationRegistry.getArguments().getString("usbTest") == "true")
        val prefs = app.getSharedPreferences("display", 0)
        val hadIntro = prefs.getBoolean("introSeen", false)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        lateinit var activity: MainActivity
        scenario.onActivity { activity = it }
        lateinit var model: RunViewModel
        val created = mutableListOf<Long>()
        fun awaitReport(): Long {
            var id: Long? = null
            waitFor("saved report", 120000) {
                inst.runOnMainSync {
                    val current = model.state
                    if (current is RunState.Failed) error("Failed: ${current.code}")
                    id = (current as? RunState.Done)?.id
                }
                id != null
            }
            return checkNotNull(id).also { created.add(it) }
        }
        fun rename(id: Long, title: String) {
            inst.runOnMainSync { model.update(id, title, "측면 촬영") {} }
            waitFor("rename") { model.records?.any { it.id == id && it.name == title && it.memo.contains("10.0 km/h") } == true }
        }
        try {
            if (!hadIntro) {
                text("한 보폭씩 살펴보세요")
                capture(activity, "00-welcome")
                text("시작하기", true, scroll = true)
            }
            text("PC 연결됨")
            val empty = modelReadyForCapture(activity)
            if (empty) capture(activity, "01-home")
            text("설정", true)
            text("사용 안내")
            capture(activity, "06-settings")
            text("점수와 관절선 읽기", true)
            text("동점이면")
            text("홈", true)
            text("영상 준비하기", true)
            text("갤러리에서 영상 선택")
            capture(activity, "02-guide")
            val largeUpload = InstrumentationRegistry.getArguments().getString("largeUpload") == "true"
            val fixture = if (largeUpload) "limit.mp4" else "test3.mp4"
            inst.runOnMainSync {
                model = ViewModelProvider(activity)[RunViewModel::class.java]
                model.select(Uri.fromFile(File(app.noBackupFilesDir, "checks/$fixture")))
            }
            text("영상 미리보기")
            inst.runOnMainSync { model.speed = "10" }
            text("분석 시작", true, scroll = true)
            if (largeUpload) {
                text("USB로 영상 전송 중")
                waitFor("intermediate upload percentage") {
                    val root = inst.uiAutomation.rootInActiveWindow ?: return@waitFor false
                    root.packageName?.toString() == app.packageName && nodes(root).any {
                        it.text?.toString()?.matches(Regex("[1-9][0-9]?%")) == true
                    }
                }
                capture(activity, "10-upload")
            }
            text("자세 분석 중", timeout = 30000)
            text("전송 완료 100%")
            text("분석 경과 1초")
            capture(activity, "07-running")
            scenario.moveToState(Lifecycle.State.CREATED)
            SystemClock.sleep(500)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.recreate()
            scenario.onActivity {
                activity = it
                check(ViewModelProvider(it)[RunViewModel::class.java] === model)
            }
            val first = awaitReport()
            text("저장한 리포트 보기")
            capture(activity, "03-complete")
            text("저장한 리포트 보기", true)
            text("보폭 비교 및 탐색")
            capture(activity, "04-result")
            text("보폭 비교 및 탐색", true)
            text("최저 보폭")
            captureEmulatorDialog("17-compare")
            text("회복", true)
            text("추정 오차")
            text("보폭별", true)
            text("이전")
            captureEmulatorDialog("18-browse")
            text("단계별 최저", true)
            text("회복 최저")
            captureEmulatorDialog("19-minimum")
            text("보폭 탐색 닫기", true)
            SystemClock.sleep(400)
            val insights = InstrumentationRegistry.getArguments().getString("checkGuides") == "true"
            if (insights) {
                text("케이던스", true, scroll = true)
                SystemClock.sleep(500)
                text("분당 걸음 수를 추정해요")
                capture(activity, "11-cadence")
                text("케이던스", true)
                text("맞춤 피드백", true)
                text("제동 중 무릎 굽힘")
                SystemClock.sleep(450)
                text("착지 후 무릎 굽힘", scroll = true)
                captureEmulatorDialog("12-guides")
                text("착지 후 무릎 굽힘", true, scroll = true)
                text("YouTube에서 열까요?")
                captureEmulatorDialog("13-confirm")
                text("취소", true)
                SystemClock.sleep(420)
                text("장면 보기", true)
                text("2배 확대")
                text("대표 보폭 · 제동")
                text("확대 닫기", true)
                SystemClock.sleep(420)
            }
            centerComparison(activity)
            text("장면별 관절선", scroll = true)
            for (phase in listOf("제동", "추진", "회복", "착지")) {
                if (!insights || phase != "제동") text(phase, true)
                text("$phase 측정 결과", scroll = true)
                if (phase == "제동") {
                    if (insights) text("착지 후 무릎 굽힘", scroll = true)
                    capture(activity, "05-braking")
                }
            }
            if (empty) {
                rename(first, "러닝 1")
                text("리포트", true)
                text("편집", true, scroll = true)
                text("기록 편집")
                text("취소", true)
                inst.runOnMainSync { model.select(Uri.fromFile(File(app.noBackupFilesDir, "checks/test2.mp4"))) }
                waitFor("ready") { model.state == RunState.Ready }
                inst.runOnMainSync { model.speed = "10"; model.start() }
                rename(awaitReport(), "러닝 2")
                text("저장한 기록 2건")
                capture(activity, "08-history")
                if (insights) {
                    text("러닝 2", true)
                    text("12개 중 12개 충족", scroll = true)
                    text("38개 중 32개에서 확인 필요", scroll = true)
                    capture(activity, "14-complete")
                    text("전체 보폭 분석", true)
                    text("32회 · 84%", scroll = true)
                    capture(activity, "15-summary")
                    inst.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                    text("저장한 기록 2건")
                }
                text("기록 비교", true)
                text("비교 취소")
                text("러닝 1", true, scroll = true)
                text("러닝 2", true)
                text("선택한 두 기록 비교", true)
                text("대표 보폭 점수", scroll = true)
                if (insights) text("분석 구간의 분당 걸음 수 변화예요.", scroll = true)
                capture(activity, "09-compare")
                if (insights) {
                    text("제동", true, scroll = true)
                    centerComparison(activity)
                    capture(activity, "16-pictures")
                    text("이전 · 오른발")
                    text("이후 · 왼발")
                    text("양쪽에 같은 단계를 표시해요", scroll = true)
                }
            }
        } finally {
            for (id in created) {
                inst.runOnMainSync { model.delete(id) }
                waitFor("delete") { model.records?.none { it.id == id } == true }
            }
            scenario.close()
            if (!hadIntro) prefs.edit().remove("introSeen").commit()
        }
    }
}
