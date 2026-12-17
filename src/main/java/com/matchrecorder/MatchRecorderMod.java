package com.matchrecorder;

import com.matchrecorder.ui.AnalysisScreen;
import com.matchrecorder.ui.RecordingsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

public class MatchRecorderMod implements ClientModInitializer {
    private boolean toggleWas, menuWas;

    @Override
    public void onInitializeClient() {
        Config.load();
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private static boolean down(int key) {
        long window = GLFW.glfwGetCurrentContext();
        return window != 0L && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }

    private void tick(Minecraft mc) {
        boolean toggle = down(Config.get().toggleKey);
        boolean menu = down(Config.get().menuKey);

        // Record key: only when playing (not while chat or any menu is open)
        if (toggle && !toggleWas && mc.screen == null && mc.player != null) {
            Recorder.toggle(mc);
        }

        // Menu key: opens the recordings list, closes it if already open
        if (menu && !menuWas) {
            if (mc.screen instanceof RecordingsScreen || mc.screen instanceof AnalysisScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null || mc.screen instanceof TitleScreen) {
                mc.setScreen(new RecordingsScreen(mc.screen));
            }
        }

        toggleWas = toggle;
        menuWas = menu;
        Recorder.tick(mc);
    }
}
