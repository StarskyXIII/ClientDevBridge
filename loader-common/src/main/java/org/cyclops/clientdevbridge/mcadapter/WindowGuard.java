package org.cyclops.clientdevbridge.mcadapter;

import com.mojang.blaze3d.platform.Window;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import org.cyclops.clientdevbridge.protocol.Json;
import org.cyclops.clientdevbridge.protocol.RpcException;
import org.lwjgl.glfw.GLFW;

public final class WindowGuard {

    private WindowGuard() {
    }

    static boolean iconified(Window window) {
        return GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE;
    }

    static JsonObject status() {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        JsonObject state = Json.object();
        state.addProperty("visible", GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_VISIBLE) == GLFW.GLFW_TRUE);
        state.addProperty("active", minecraft.isWindowActive());
        state.addProperty("iconified", iconified(window));
        int[] size = framebuffer(window);
        state.add("framebuffer", Json.arrayOfNumbers(size[0], size[1]));
        return state;
    }

    static int[] framebuffer(Window window) {
        int[] width = new int[1];
        int[] height = new int[1];
        GLFW.glfwGetFramebufferSize(window.getWindow(), width, height);
        return new int[] { width[0], height[0] };
    }

    public static void requireFramebuffer() {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        var target = minecraft.getMainRenderTarget();
        int[] framebuffer = framebuffer(window);
        if (iconified(window) || framebuffer[0] <= 1 || framebuffer[1] <= 1
                || target.width <= 1 || target.height <= 1) {
            throw RpcException.illegalState("Restore the client window before capturing a screenshot.");
        }
    }

}
