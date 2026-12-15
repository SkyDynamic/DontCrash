package io.github.skydynamic.dontcrash.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import io.github.skydynamic.dontcrash.analysis.CrashCategory;
import io.github.skydynamic.dontcrash.report.Report;

class UiPreviewTest {
    @Test
    void rendersPreviewWhenRequested() throws Exception {
        String target = System.getProperty("dontcrash.preview");
        if (target == null || target.isBlank()) {
            assertTrue(true, "preview not requested");
            return;
        }

        UiModel model = new UiModel();
        model.setReports(sampleReports());
        model.setStartupActions(List.of(new io.github.skydynamic.dontcrash.config.RuntimeState.Action(
                "mod-a", "mod-a.jar.disable", "缺少前置 mod-b", "disable")));

        Path path = Path.of(target);
        Files.createDirectories(path.getParent());
        writePreview(model, 0, path);
        Path conflictPath = path.resolveSibling(stripExtension(path.getFileName().toString()) + "-conflict.png");
        writePreview(model, model.reports().size() - 1, conflictPath);

        Path noticePath = path.resolveSibling(stripExtension(path.getFileName().toString()) + "-notice.png");
        NoticeModel notice = new NoticeModel();
        notice.setArgument("-javaagent:D:\\instances\\test\\mods\\dontcrash-1.21.1.jar");
        UiPreviewRenderer noticeRenderer = new UiPreviewRenderer(1280, 720);
        NoticePainter.draw(notice, noticeRenderer);
        ImageIO.write(noticeRenderer.image(), "png", noticePath.toFile());

        assertTrue(Files.size(path) > 0, "preview image must be written");
        assertTrue(Files.size(conflictPath) > 0, "conflict preview image must be written");
        assertTrue(Files.size(noticePath) > 0, "notice preview image must be written");
    }

    private static void writePreview(UiModel model, int selected, Path path) throws Exception {
        model.select(selected);
        UiPreviewRenderer renderer = new UiPreviewRenderer(1280, 720);
        UiPainter.draw(model, renderer);
        ImageIO.write(renderer.image(), "png", path.toFile());
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    @Test
    void renderedScreenHasContentInEveryRegion() throws Exception {
        UiModel model = new UiModel();
        model.setReports(sampleReports());
        model.setViewport(1280, 720);

        UiPreviewRenderer renderer = new UiPreviewRenderer(1280, 720);
        UiPainter.draw(model, renderer);
        model.setViewport(1280, 720, renderer::textWidth);
        BufferedImage image = renderer.image();

        int leftPane = countNonBackground(image, 8, model.listTop() + 2, model.listRight() - 8, model.listTop() + 60);
        int rightPane = countNonBackground(image, model.detailLeft() + 8, model.listTop() + 2,
                model.detailRight() - 8, model.listBottom() - 2);
        int footer = countNonBackground(image, 8, 720 - model.footerHeight() + 2, 700, 718);
        int header = countNonBackground(image, 8, 2, 600, model.headerHeight() - 4);

        assertTrue(leftPane > 100, "left list must render rows, got " + leftPane + " pixels");
        assertTrue(rightPane > 500, "right detail pane must render a stack trace, got " + rightPane + " pixels");
        assertTrue(footer > 500, "footer must render buttons, got " + footer + " pixels");
        assertTrue(header > 50, "header must render a title, got " + header + " pixels");
        int border = image.getRGB(model.listRight() - 1, model.listTop() + 30);
        int inside = image.getRGB(model.listRight() - 20, model.listTop() + 30);
        assertTrue(border != inside, "pane border must differ from pane background");
    }

    private static int countNonBackground(BufferedImage image, int x1, int y1, int x2, int y2) {
        int reference = image.getRGB(Math.min(x1, x2 - 1), Math.min(y1, y2 - 1));
        int count = 0;
        for (int y = Math.max(0, y1); y < Math.min(image.getHeight(), y2); y++) {
            for (int x = Math.max(0, x1); x < Math.min(image.getWidth(), x2); x++) {
                if (image.getRGB(x, y) != reference) {
                    count++;
                }
            }
        }
        return count;
    }

    static List<Report> sampleReports() {
        List<Report> reports = new ArrayList<>();

        Report mixin = new Report()
                .id("r1")
                .phase("mixin-apply")
                .category(CrashCategory.MIXIN_FAILURE)
                .summary("mixin 配置 sodium.mixins.json 无法应用到 net.minecraft.client.renderer.chunk.RenderSection（Mixin 目标不存在）")
                .detail("config=sodium.mixins.json;mixin=me.jellysquid.mods.sodium.mixin.Foo;target=net.minecraft.client.renderer.chunk.RenderSection")
                .primaryModId("sodium")
                .addMod(new Report.ModRef("sodium", "Sodium", "0.5.11", "/mods/sodium-fabric-0.5.11.jar", Report.ROLE_PRIMARY));
        mixin.chain().add(new Report.ThrowableInfo("org.spongepowered.asm.mixin.throwables.MixinApplyError",
                "An error was encountered while applying mixins",
                List.of("at org.spongepowered.asm.mixin.transformer.MixinApplicatorStandard.applyMixin(MixinApplicatorStandard.java:338)",
                        "at org.spongepowered.asm.mixin.transformer.MixinProcessor.applyMixins(MixinProcessor.java:363)",
                        "at net.minecraft.client.renderer.chunk.RenderSection.<init>(RenderSection.java:22)",
                        "at net.minecraft.client.renderer.chunk.ChunkBuilder.<init>(ChunkBuilder.java:65)"),
                List.of(new Report.ThrowableInfo("me.jellysquid.mods.sodium.mixin.InvalidInjectionException",
                        "Critical injection failure: @Inject annotation on method 'onRender' could not find any targets matching 'renderChunk'",
                        List.of("at org.spongepowered.asm.mixin.injection.struct.InjectionInfo.findMethods(InjectionInfo.java:140)",
                                "at org.spongepowered.asm.mixin.injection.struct.InjectionInfo.postInject(InjectionInfo.java:118)"),
                        List.of()))));
        reports.add(mixin);

        Report missing = new Report()
                .id("r2")
                .phase("entrypoint:main")
                .category(CrashCategory.MISSING_CLASS)
                .summary("缺少 Create 提供的类 com.simibubi.create.foundation.block.IBE（前置未安装或版本不符）")
                .detail("com/simibubi/create/foundation/block/IBE")
                .primaryModId("create_connected")
                .addMod(new Report.ModRef("create_connected", "Create: Connected", "0.9.2", "/mods/create_connected-0.9.2.jar", Report.ROLE_PRIMARY))
                .addMod(new Report.ModRef("create", "Create", "0.5.1", "/mods/create-0.5.1.jar", Report.ROLE_INVOLVED));
        missing.chain().add(new Report.ThrowableInfo("java.lang.NoClassDefFoundError",
                "com/simibubi/create/foundation/block/IBE",
                List.of("at com.simibubi.create_connected.CreateConnected.onInitialize(CreateConnected.java:31)",
                        "at net.fabricmc.loader.impl.FabricLoaderImpl.invokeEntrypoints(FabricLoaderImpl.java:414)",
                        "at net.fabricmc.loader.impl.game.minecraft.Hooks.startClient(Hooks.java:56)"),
                List.of(new Report.ThrowableInfo("java.lang.ClassNotFoundException",
                        "com.simibubi.create.foundation.block.IBE",
                        List.of("at java.base/jdk.internal.loader.BuiltinClassLoader.loadClass(BuiltinClassLoader.java:641)",
                                "at net.fabricmc.loader.impl.launch.knot.KnotClassDelegate.loadClass(KnotClassDelegate.java:240)"),
                        List.of()))));
        reports.add(missing);

        Report conflict = new Report()
                .id("r3")
                .phase("entrypoint:main")
                .category(CrashCategory.CONFLICT)
                .summary("初始化时抛出 IllegalStateException: Reached an impossible state: the block state registry was already frozen")
                .detail("main")
                .primaryModId("mod_a")
                .conflictGroupId("mod_a+mod_b")
                .addMod(new Report.ModRef("mod_a", "Amethyst Tweaks", "1.4.0", "/mods/amethyst-tweaks-1.4.0.jar", Report.ROLE_PRIMARY))
                .addMod(new Report.ModRef("mod_b", "Registry Replacer", "2.1.3", "/mods/registry-replacer-2.1.3.jar", Report.ROLE_INVOLVED));
        conflict.chain().add(new Report.ThrowableInfo("java.lang.RuntimeException",
                "Could not execute entrypoint stage 'main' due to errors, provided by 'mod_a' at 'com.example.amethyst.AmethystInit'!",
                List.of("at net.fabricmc.loader.impl.FabricLoaderImpl.lambda$invokeEntrypoints$0(FabricLoaderImpl.java:418)",
                        "at net.fabricmc.loader.impl.FabricLoaderImpl.invokeEntrypoints(FabricLoaderImpl.java:416)"),
                List.of(new Report.ThrowableInfo("java.lang.IllegalStateException",
                        "Reached an impossible state: the block state registry was already frozen",
                        List.of("at com.example.registryreplacer.RegistryFreezer.lock(RegistryFreezer.java:88)",
                                "at com.example.amethyst.AmethystInit.onInitialize(AmethystInit.java:57)"),
                        List.of()))));
        reports.add(conflict);

        return reports;
    }
}
