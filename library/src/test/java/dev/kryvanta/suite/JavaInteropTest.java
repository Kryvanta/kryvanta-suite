package dev.kryvanta.suite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.concurrent.Executor;
import org.junit.Test;

/** Ensures the library remains cleanly callable from Java without the Kotlin plugin. */
public class JavaInteropTest {
    @Test
    public void apiIsCallableFromJava() {
        Executor direct = Runnable::run;
        UpdateClient client = new UpdateClient("Kryvanta/SampleApp", "SampleApp", "SampleApp", direct, direct,
                "http://127.0.0.1:1/api", "http://127.0.0.1:1/latest");
        final Release[] seen = {new Release("unset", "", null)};
        Release withHash = new Release("0.2.3", "https://example.com", "https://example.com/a.apk", "ab".repeat(32));
        assertEquals("ab".repeat(32), withHash.getSha256());
        client.check(release -> seen[0] = release);
        assertEquals(null, seen[0]);

        DownloadListener listener = new DownloadListener() {
            @Override public void onProgress(int percent) { }
            @Override public void onFinished(File apk) { }
            @Override public void onFailed(String reason) { }
        };
        assertTrue(listener != null);

        assertTrue(Versions.isNewer("0.2.3", "0.2.2"));
        assertEquals(0xFF09090B, SuiteColors.Bg);

        int versionCode = 23;
        CrashReporter reporter = new CrashReporter("SampleApp", "Kryvanta/SampleApp", "0.2.3", versionCode,
                new File("last-crash.txt"));
        assertTrue(reporter.bugReportUrl().startsWith("https://github.com/Kryvanta/SampleApp/issues/new?"));
        assertTrue(CrashReporter.deviceSummary().contains("Android"));
    }
}
