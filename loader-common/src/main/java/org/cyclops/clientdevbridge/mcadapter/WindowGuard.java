package org.cyclops.clientdevbridge.mcadapter;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.cyclops.clientdevbridge.protocol.RpcException;
import org.lwjgl.glfw.GLFW;

public final class WindowGuard {

    private WindowGuard() {
    }

    static boolean iconified(Window window) {
        return GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE;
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
