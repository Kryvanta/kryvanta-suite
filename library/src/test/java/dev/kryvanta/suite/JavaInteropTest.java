package dev.kryvanta.suite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.concurrent.Executor;
import org.junit.Test;

/** Virexon calls the library from Java without the Kotlin plugin; this keeps that API shape compiling. */
public class JavaInteropTest {
    @Test
    public void apiIsCallableFromJava() {
        Executor direct = Runnable::run;
        UpdateClient client = new UpdateClient("Kryvanta/Virexon", "Virexon", "Virexon", direct, direct,
                "http://127.0.0.1:1/api", "http://127.0.0.1:1/latest");
        final Release[] seen = {new Release("unset", "", null)};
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
        CrashReporter reporter = new CrashReporter("Virexon", "Kryvanta/Virexon", "0.2.3", versionCode,
                new File("last-crash.txt"));
        assertTrue(reporter.bugReportUrl().startsWith("https://github.com/Kryvanta/Virexon/issues/new?"));
        assertTrue(CrashReporter.deviceSummary().contains("Android"));
    }
}
