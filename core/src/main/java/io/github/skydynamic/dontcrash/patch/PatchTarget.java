package io.github.skydynamic.dontcrash.patch;

record PatchTarget(String label, String internalName, String methodName, String methodDesc,
        String hookName, String hookDesc, int[] pushedSlots, boolean critical) {

    String internalNameOfHook() {
        return PatchTargets.HOOK_OWNER;
    }
}
