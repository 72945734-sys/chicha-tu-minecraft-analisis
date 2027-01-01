package com.elfr8d.chichatuminecraft.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;

/**
 * Reflection bridge to AuthMeApi#isAuthenticated(Player) so right-click listeners
 * that must receive uncancelled RIGHT_CLICK_AIR events still respect AuthMe login state.
 */
public final class AuthBridge {

    private static volatile boolean initialized = false;
    private static volatile Method getInstanceMethod;
    private static volatile Method isAuthenticatedMethod;

    private AuthBridge() {
    }

    public static boolean isAuthenticated(Player player) {
        if (player == null) {
            return false;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("AuthMe")) {
            return true;
        }
        if (!initialized) {
            synchronized (AuthBridge.class) {
                if (!initialized) {
                    try {
                        Class<?> apiClass = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
                        getInstanceMethod = apiClass.getMethod("getInstance");
                        isAuthenticatedMethod = apiClass.getMethod("isAuthenticated", Player.class);
                    } catch (Throwable ignored) {
                        getInstanceMethod = null;
                        isAuthenticatedMethod = null;
                    }
                    initialized = true;
                }
            }
        }
        if (getInstanceMethod == null || isAuthenticatedMethod == null) {
            return true;
        }
        try {
            Object instance = getInstanceMethod.invoke(null);
            if (instance == null) {
                return true;
            }
            Object res = isAuthenticatedMethod.invoke(instance, player);
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return true;
        }
    }
}
