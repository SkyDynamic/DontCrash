package io.github.skydynamic.dontcrash.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CrashClassifierTest {
    @TempDir
    static Path tmp;

    private static ModIndex index;

    @BeforeAll
    static void buildIndex() throws IOException {
        TestJars.create(tmp, "provider.jar",
                TestJars.metadata("provider", "Provider Mod", "provider.mixins.json"),
                "com/example/provider/Api", "com/example/provider/a/b/Deep");
        TestJars.create(tmp, "consumer.jar",
                TestJars.metadata("consumer", "Consumer Mod", "consumer.mixins.json"),
                "com/example/consumer/Entry");
        index = ModIndex.build(List.of(
                new ModIndex.ModEntry("provider", "Provider Mod", "1.0.0", tmp.resolve("provider.jar").toString()),
                new ModIndex.ModEntry("consumer", "Consumer Mod", "1.0.0", tmp.resolve("consumer.jar").toString())));
    }

    @Test
    void missingClassIsAttributedToTheProvidingMod() {
        Throwable failure = new NoClassDefFoundError("com/example/provider/Api");
        CrashClassifier.Analysis analysis = CrashClassifier.classify(
                failure, "entrypoint:main", "main", index);

        assertEquals(CrashCategory.MISSING_CLASS, analysis.category());
        assertTrue(analysis.involvedMods().contains("provider"), "provider should be implicated");
        assertTrue(analysis.summary().contains("Provider Mod"), analysis.summary());
    }

    @Test
    void unknownMissingClassStaysUnattributed() {
        CrashClassifier.Analysis analysis = CrashClassifier.classify(
                new NoClassDefFoundError("org/unknown/Thing"), "entrypoint:main", "", index);
        assertEquals(CrashCategory.MISSING_CLASS, analysis.category());
        assertTrue(analysis.involvedMods().isEmpty());
    }

    @Test
    void symbolMismatchIsReportedAsVersionMismatch() {
        CrashClassifier.Analysis analysis = CrashClassifier.classify(
                new NoSuchMethodError("com.example.provider.Api.nope()V"), "entrypoint:main", "", index);
        assertEquals(CrashCategory.SYMBOL_MISMATCH, analysis.category());
        assertTrue(analysis.summary().contains("Api.nope"), analysis.summary());
    }

    @Test
    void javaVersionProblemIsDetected() {
        CrashClassifier.Analysis analysis = CrashClassifier.classify(
                new UnsupportedClassVersionError("com/example/A has been compiled by a more recent version "
                        + "(class file version 65.0)"), "entrypoint:main", "", index);
        assertEquals(CrashCategory.WRONG_JAVA, analysis.category());
        assertTrue(analysis.detail().contains("65"));
    }

    @Test
    void outOfMemoryIsFatalAndMustNotBeSwallowed() {
        CrashClassifier.Analysis analysis = CrashClassifier.classify(
                new OutOfMemoryError("Java heap space"), "entrypoint:main", "", index);
        assertEquals(CrashCategory.FATAL, analysis.category());
        assertTrue(analysis.category().fatal());
    }

    @Test
    void staticInitializerFailureIsInitFault() {
        Throwable failure = new ExceptionInInitializerError(new IllegalStateException("boom"));
        CrashClassifier.Analysis analysis = CrashClassifier.classify(failure, "entrypoint:main", "", index);
        assertEquals(CrashCategory.INIT_FAULT, analysis.category());
        assertTrue(analysis.summary().contains("静态初始化"), analysis.summary());
    }

    @Test
    void entrypointAggregateNamesTheMod() {
        RuntimeException aggregated = new RuntimeException(
                "Could not execute entrypoint stage 'main' due to errors, provided by 'consumer' at 'com.example.consumer.Entry'!",
                new IllegalStateException("kaboom"));
        CrashClassifier.Analysis analysis = CrashClassifier.classify(aggregated, "entrypoint:main", "main", index);
        assertEquals("consumer", analysis.primaryModId());
        assertTrue(analysis.involvedMods().contains("consumer"));
    }

    @Test
    void twoImplicatedModsBecomeAConflictCandidate() {
        RuntimeException aggregated = new RuntimeException(
                "Could not execute entrypoint stage 'main' due to errors, provided by 'consumer' at 'x'; "
                        + "provided by 'provider' at 'y'",
                new NoClassDefFoundError("com/example/provider/Api"));
        CrashClassifier.Analysis analysis = CrashClassifier.classify(aggregated, "entrypoint:main", "", index);
        assertTrue(analysis.isConflict(), "expected a conflict candidate: " + analysis.involvedMods());
        assertTrue(analysis.involvedMods().containsAll(List.of("consumer", "provider")));
    }

    @Test
    void missingClassIsAttributedToTheCrashingModWhenTheProviderIsUnknown() {
        NoClassDefFoundError failure = new NoClassDefFoundError("com/example/absent/Api");
        failure.setStackTrace(new StackTraceElement[] {
                new StackTraceElement("com.example.consumer.Entry", "onInitialize", "Entry.java", 12)});

        CrashClassifier.Analysis analysis = CrashClassifier.classify(failure, "entrypoint:main", "", index);

        assertEquals(CrashCategory.MISSING_CLASS, analysis.category());
        assertEquals("consumer", analysis.primaryModId(), "frames should attribute the crashing mod");
        assertTrue(analysis.summary().contains("com/example/absent/Api"), analysis.summary());
    }

    @Test
    void mixinFailureIsAttributedByConfigName() {
        Throwable failure = new org.spongepowered.asm.mixin.throwables.MixinApplyError(
                "An error was encountered while applying mixins", new IllegalStateException("bad"));
        CrashClassifier.Analysis analysis = CrashClassifier.classify(
                failure, "mixin-apply", "config=provider.mixins.json;mixin=com.example.ProviderMixin;target=com.example.Target", index);
        assertEquals(CrashCategory.MIXIN_FAILURE, analysis.category());
        assertEquals("provider", analysis.primaryModId());
    }
}
