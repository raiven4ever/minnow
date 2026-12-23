package minnow.audit;

import com.android.tools.lint.checks.infrastructure.LintDetectorTest;
import com.android.tools.lint.checks.infrastructure.TestMode;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Issue;

import java.util.List;
import org.junit.Test;

public class LanguageDetectorTest extends LintDetectorTest {
    @Override protected Detector getDetector() { return new LanguageDetector(); }
    @Override protected List<Issue> getIssues() { return new Registry().getIssues(); }

    @Test public void testKotlinRequiresUsage() {
        lint().allowMissingSdk().testModes(TestMode.DEFAULT).files(
                java("package androidx.compose.runtime; public @interface Composable {}"),
                kotlin("src/example/Bad.kt", """
                        package example
                        import androidx.compose.runtime.Composable
                        // @Composable
                        class Bad(val name: String = "androidx.compose.ui.Modifier")
                        """),
                kotlin("src/test/example/Plain.kt", "package example\nclass Plain")
        ).run().expectErrorCount(2).expectContains("KotlinRequiresCompose");
    }

    @Test public void testComposeSymbols() {
        lint().allowMissingSdk().testModes(TestMode.DEFAULT).files(
                java("package androidx.compose.runtime; public @interface Composable {}"),
                java("package androidx.compose.ui; public interface Modifier {}"),
                java("package androidx.activity.compose; public class Api { public static void setContent() {} }"),
                kotlin("src/example/Screen.kt", """
                        package example
                        import androidx.compose.runtime.Composable as Screen
                        @Screen fun Board() {}
                        """),
                kotlin("src/example/Style.kt", "package example\nclass Style(val m: androidx.compose.ui.Modifier)"),
                kotlin("src/example/Host.kt", "package example\nfun host() = androidx.activity.compose.Api.setContent()")
        ).run().expectClean();
    }

    @Test public void testJavaBoundary() {
        lint().allowMissingSdk().testModes(TestMode.DEFAULT).files(
                java("package androidx.compose.ui; public interface Modifier {}"),
                java("package android.widget; public class Button {}"),
                java("package example; class Mixed { androidx.compose.ui.Modifier m; android.widget.Button b; }")
        ).run().expectErrorCount(2).expectContains("JavaForbidsCompose").expectContains("BackendForbidsUI");
    }

    @Test public void testPortableCodeRejectsPlatformDependencies() {
        lint().allowMissingSdk().testModes(TestMode.DEFAULT).files(
                java("package android.os; public class Bundle {}"),
                java("package androidx.lifecycle; public class Lifecycle {}"),
                java("package io.github.raiven4ever.minnow; public class R {}"),
                java("package io.github.raiven4ever.minnow.android; public class Store {}"),
                java("""
                        package io.github.raiven4ever.minnow.chess;
                        import io.github.raiven4ever.minnow.R;
                        class Fen {}
                        """),
                java("""
                        package io.github.raiven4ever.minnow.engine.search;
                        class Search { android.os.Bundle options; }
                        """),
                java("""
                        package io.github.raiven4ever.minnow.training;
                        class Session {
                            androidx.lifecycle.Lifecycle state;
                            java.util.List<io.github.raiven4ever.minnow.android.Store> stores;
                        }
                        """)
        ).run().expectErrorCount(4).expectContains("PortableForbidsAndroid")
                .expectContains("PortableForbidsPlatform");
    }

    @Test public void testOnlyDownwardDependencies() {
        lint().allowMissingSdk().testModes(TestMode.DEFAULT).files(
                java("package io.github.raiven4ever.minnow.training; public class Session {}"),
                java("""
                        package io.github.raiven4ever.minnow.engine;
                        import io.github.raiven4ever.minnow.training.Session;
                        public class Engine { Session session; }
                        """),
                java("""
                        package io.github.raiven4ever.minnow.chess;
                        class Chess { io.github.raiven4ever.minnow.engine.Engine engine; }
                        """),
                java("""
                        package io.github.raiven4ever.minnow.chess.pgn;
                        import io.github.raiven4ever.minnow.training.*;
                        class Parser {}
                        """)
        ).run().expectErrorCount(3).expectContains("ChessForbidsEngine").expectContains("EngineForbidsTraining");
    }

    @Test public void testPortableLayersAndPlatformAdapter() {
        lint().allowMissingSdk().testModes(TestMode.DEFAULT).files(
                java("package android.os; public class Bundle {}"),
                java("package io.github.raiven4ever.minnow.chess; public class Chess {}"),
                java("""
                        package io.github.raiven4ever.minnow.engine;
                        public class Engine { io.github.raiven4ever.minnow.chess.Chess board; }
                        """),
                java("""
                        package io.github.raiven4ever.minnow.training;
                        public class Session { io.github.raiven4ever.minnow.engine.Engine engine; }
                        """),
                java("""
                        package io.github.raiven4ever.minnow.android;
                        class Store {
                            android.os.Bundle state;
                            io.github.raiven4ever.minnow.training.Session session;
                        }
                        """)
        ).run().expectClean();
    }
}
