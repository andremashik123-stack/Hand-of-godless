package dev.godless;

/** Plain data holder, safe to load on both sides. */
public final class ClientState {
    public static int mask = 0;
    public static int sel = -1;
    public static float energy = 0, max = 1000;
    public static boolean op = false;
}
