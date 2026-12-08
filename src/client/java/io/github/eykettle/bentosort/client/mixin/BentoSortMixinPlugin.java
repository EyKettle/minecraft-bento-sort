package io.github.eykettle.bentosort.client.mixin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class BentoSortMixinPlugin implements IMixinConfigPlugin {

    static final String MOUSE_TWEAKS_MAIN = "yalter.mousetweaks.Main";
    static final String FIND_PUSH_SLOTS =
            "findPushSlots(Ljava/util/List;Lnet/minecraft/world/inventory/Slot;IZ)Ljava/util/List;";

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return !MOUSE_TWEAKS_MAIN.equals(targetClassName)
                || FabricLoader.getInstance().getModContainer("mousetweaks")
                        .flatMap(mod -> mod.findPath(MOUSE_TWEAKS_MAIN.replace('.', '/') + ".class"))
                        .filter(BentoSortMixinPlugin::hasPushSlotMethod).isPresent();
    }

    // An optional injection can still merge its handler when there is no matching
    // method. Check the installed class without loading it before applying the mixin.
    private static boolean hasPushSlotMethod(Path path) {
        try (var bytes = Files.newInputStream(path)) {
            ClassNode target = new ClassNode();
            int skip = ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES;
            new ClassReader(bytes).accept(target, skip);
            return target.methods.stream().anyMatch(method ->
                    FIND_PUSH_SLOTS.equals(method.name + method.desc)
                            && (method.access & Opcodes.ACC_STATIC) != 0
                            && (method.access & (Opcodes.ACC_NATIVE | Opcodes.ACC_ABSTRACT)) == 0);
        } catch (IOException | IllegalArgumentException unreadable) {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName,
            IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName,
            IMixinInfo mixinInfo) {
    }
}
