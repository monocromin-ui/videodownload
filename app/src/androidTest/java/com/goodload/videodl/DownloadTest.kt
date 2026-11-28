package com.goodload.videodl

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DownloadTest {

    private fun log(msg: String) = msg.chunked(3000).forEach { Log.i("VideoDLTest", it) }

    private fun run(url: String, audio: Boolean, playlist: Boolean = false) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        YoutubeDL.getInstance().init(ctx)
        FFmpeg.getInstance().init(ctx)
        try {
            log("update: " + YoutubeDL.getInstance().updateYoutubeDL(ctx))
        } catch (e: Exception) { log("update failed: $e") }
        log("yt-dlp version: " + YoutubeDL.getInstance().version(ctx))
        log("qjs: " + Downloader.qjsPath(ctx))

        val dir = File(ctx.cacheDir, "test-$audio").apply { deleteRecursively(); mkdirs() }
        val req = Downloader.buildRequest(ctx, url, audio, dir, playlist)
        try {
            val r = YoutubeDL.getInstance().execute(req, "test-$audio")
            log("OUT:\n" + r.out)
            log("ERR:\n" + r.err)
        } catch (e: Exception) {
            log("EXCEPTION:\n" + e.message)
            // GitHub 서버(데이터센터 IP)는 YouTube가 봇으로 차단함 → 폰에서는 해당 없음, 건너뜀
            assumeFalse("YouTube가 CI 서버 IP를 봇으로 차단 (폰과 무관)",
                url.contains("youtu") && (e.message ?: "").contains("not a bot"))
            throw e
        }
        val files = Downloader.finishedFiles(dir)
        files.forEach { log("RESULT FILE: ${it.name} ${it.length()} bytes") }
        assertTrue("no output file", files.any { it.length() > 100_000 })
    }

    // 1) 실제 샘플 YouTube 영상
    @Test fun youtubeVideo() = run("https://youtu.be/A0h3PbJUCf8", false)
    @Test fun youtubeAudio() = run("https://youtu.be/A0h3PbJUCf8", true)

    // 2) 다운로드 → 저장 → ffmpeg(mp3 변환) 전체 흐름 검증용 일반 영상
    @Test fun genericVideo() = run("https://www.w3schools.com/html/mov_bbb.mp4", false)
    // 3) 실제 앱과 같은 경로: 포그라운드 서비스로 받고 Download/VideoDL 에 저장
    @Test fun serviceDownload() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        ctx.startForegroundService(android.content.Intent(ctx, DownloadService::class.java)
            .putExtra("url", "https://www.w3schools.com/html/mov_bbb.mp4").putExtra("audio", false))
        val end = System.currentTimeMillis() + 5 * 60_000
        while (System.currentTimeMillis() < end && !DownloadService.state.done) Thread.sleep(500)
        val s = DownloadService.state
        log("SERVICE RESULT: ${s.text}\n${s.log}")
        assertTrue("service failed: ${s.text}", s.done && !s.failed)
    }

    // 4) 재생목록 모드 옵션 검증 (YouTube 재생목록은 CI에서 봇차단 → 건너뜀)
    @Test fun youtubePlaylist() = run("https://youtube.com/playlist?list=RDiX-QaNzd-0Y&playnext=1", true, true)
    @Test fun genericPlaylistMode() = run("https://www.w3schools.com/html/mov_bbb.mp4", false, true)

    @Test fun genericAudio() = run("https://www.w3schools.com/html/mov_bbb.mp4", true)
}
