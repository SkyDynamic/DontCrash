package io.github.skydynamic.dontcrash.analysis;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.skydynamic.dontcrash.util.DcLog;
import io.github.skydynamic.dontcrash.util.Json;

public final class ModIndex {
    private final Map<String, ModEntry> mods = new LinkedHashMap<>();
    private final Map<String, String> classOwner = new HashMap<>();
    private final Map<String, String> configOwner = new HashMap<>();

    private ModIndex() {
    }

    public static ModIndex empty() {
        return new ModIndex();
    }

    public record ModEntry(String id, String name, String version, String jarPath) {
    }

    public static ModIndex build(Collection<ModEntry> entries) {
        ModIndex index = new ModIndex();
        for (ModEntry entry : entries) {
            index.mods.put(entry.id(), entry);
        }
        for (ModEntry entry : entries) {
            index.scan(entry);
        }
        DcLog.info("Mod index built: " + index.mods.size() + " mods, "
                + index.classOwner.size() + " classes, " + index.configOwner.size() + " mixin configs");
        return index;
    }

    public static ModIndex forCurrentLoader() {
        List<ModEntry> entries = new ArrayList<>();
        for (var container : net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods()) {
            try {
                String jar = "";
                for (Path path : container.getOrigin().getPaths()) {
                    if (path.getFileName() != null && path.getFileName().toString().endsWith(".jar")) {
                        jar = path.toAbsolutePath().toString();
                        break;
                    }
                }
                entries.add(new ModEntry(
                        container.getMetadata().getId(),
                        container.getMetadata().getName(),
                        container.getMetadata().getVersion().getFriendlyString(),
                        jar));
            } catch (Throwable t) {
                DcLog.debug("Skipping a mod during indexing: " + t);
            }
        }
        return build(entries);
    }

    private void scan(ModEntry entry) {
        if (entry.jarPath() == null || entry.jarPath().isEmpty()) {
            return;
        }
        try (ZipFile zip = new ZipFile(entry.jarPath())) {
            var enumeration = zip.entries();
            while (enumeration.hasMoreElements()) {
                ZipEntry zipEntry = enumeration.nextElement();
                String name = zipEntry.getName();
                if (name.startsWith("META-INF/") || zipEntry.isDirectory()) {
                    continue;
                }
                if (name.endsWith(".class")) {
                    classOwner.putIfAbsent(name.substring(0, name.length() - ".class".length()), entry.id());
                } else if (name.equals("fabric.mod.json")) {
                    try (InputStream in = zip.getInputStream(zipEntry)) {
                        readMixinConfigs(entry, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    }
                }
            }
        } catch (Throwable t) {
            DcLog.warn("Could not scan " + entry.jarPath() + " for attribution: " + t);
        }
    }

    @SuppressWarnings("unchecked")
    private void readMixinConfigs(ModEntry entry, String metadataJson) {
        try {
            Object parsed = Json.read(metadataJson);
            if (!(parsed instanceof Map)) {
                return;
            }
            Object mixins = ((Map<String, Object>) parsed).get("mixins");
            if (!(mixins instanceof List<?> list)) {
                return;
            }
            for (Object element : list) {
                if (element instanceof String config) {
                    configOwner.putIfAbsent(config, entry.id());
                } else if (element instanceof Map<?, ?> map && map.get("config") instanceof String config) {
                    configOwner.putIfAbsent(config, entry.id());
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public ModEntry mod(String id) {
        return id == null ? null : mods.get(id);
    }

    public Collection<ModEntry> mods() {
        return mods.values();
    }

    public String ownerOfClass(String className) {
        if (className == null || className.isEmpty()) {
            return null;
        }
        String internal = className.replace('.', '/');
        String owner = classOwner.get(internal);
        if (owner != null) {
            return owner;
        }
        int cut = internal.indexOf('$');
        while (cut > 0) {
            internal = internal.substring(0, cut);
            owner = classOwner.get(internal);
            if (owner != null) {
                return owner;
            }
            cut = internal.indexOf('$');
        }
        return null;
    }

    public String ownerOfMixinConfig(String configName) {
        if (configName == null) {
            return null;
        }
        String direct = configOwner.get(configName);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, String> entry : configOwner.entrySet()) {
            if (configName.endsWith(entry.getKey()) || entry.getKey().endsWith(configName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public Set<String> modsInFrames(List<String> frames) {
        Set<String> found = new LinkedHashSet<>();
        for (String frame : frames) {
            String className = classNameOfFrame(frame);
            if (className == null) {
                continue;
            }
            String owner = ownerOfClass(className);
            if (owner != null && !owner.equals("minecraft") && !owner.equals("fabricloader")) {
                found.add(owner);
            }
        }
        return found;
    }

    static String classNameOfFrame(String frame) {
        int at = frame.indexOf("at ");
        if (at < 0) {
            return null;
        }
        String rest = frame.substring(at + 3).trim();

        int prefix = rest.indexOf("//");
        if (prefix > 0 && prefix < 32) {
            rest = rest.substring(prefix + 2);
        }

        int paren = rest.indexOf('(');
        String qualified = paren > 0 ? rest.substring(0, paren) : rest;
        int lastDot = qualified.lastIndexOf('.');
        return lastDot > 0 ? qualified.substring(0, lastDot) : null;
    }
}
