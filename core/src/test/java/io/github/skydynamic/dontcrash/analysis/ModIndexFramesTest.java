package io.github.skydynamic.dontcrash.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModIndexFramesTest {
    @Test
    void stripsKnotLoaderPrefix() {
        assertEquals("io.github.skydynamic.dontcrash.fixture.StaticInitFixture",
                ModIndex.classNameOfFrame("at knot//io.github.skydynamic.dontcrash.fixture.StaticInitFixture.<clinit>(StaticInitFixture.java:14)"));
    }

    @Test
    void handlesPlainAndPrefixedFrames() {
        assertEquals("com.example.Thing",
                ModIndex.classNameOfFrame("at com.example.Thing.run(Thing.java:1)"));
        assertEquals("com.example.Thing",
                ModIndex.classNameOfFrame("at app//com.example.Thing.run(Thing.java:1)"));
        assertNull(ModIndex.classNameOfFrame("... 12 more"));
    }

    @Test
    void attributesModsFromPrefixedFrames(@TempDir Path tmp) throws IOException {
        Path jar = TestJars.create(tmp, "mod.jar", TestJars.metadata("mod-a", "Mod A"),
                "com/example/Thing");

        ModIndex index = ModIndex.build(List.of(new ModIndex.ModEntry("mod-a", "Mod A", "1.0", jar.toString())));
        var owners = index.modsInFrames(List.of(
                "at knot//com.example.Thing.run(Thing.java:1)",
                "at java.base/java.lang.Thread.run(Thread.java:1583)"));

        assertEquals(1, owners.size());
        assertEquals("mod-a", owners.iterator().next());
    }
}
