package dev.godless;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Plain data holder, safe to load on both sides. */
public final class ClientState {
    public static int mask = 0;
    public static int sel = -1;
    public static float energy = 0, max = 1000;
    public static boolean op = false;
    public static int cel = 0;          // 0 none, 1 sun in hand, 2 moon in hand
    public static boolean phase = false;
    public static boolean imm = false;
    public static long ranks = 0;
    public static int omniTicks = 0;
    public static final Map<UUID, Float> SCALES = new HashMap<>();

    public static void reset() {
        mask = 0; sel = -1; energy = 0; op = false; cel = 0; phase = false; imm = false; ranks = 0; omniTicks = 0; SCALES.clear();
    }
}
