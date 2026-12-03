package com.example.restudy;

import android.app.Activity;
import android.content.Intent;

/** Small navigation helper shared by the login, sign up, onboarding and home screens. */
public final class Navigation {

    private Navigation() {}

    /**
     * Opens a screen as the ONLY screen in the back stack, then closes the current one.
     * Used after logging in / out or finishing setup, so pressing Back can't return to the
     * login or setup screens.
     */
    public static void startFresh(Activity from, Class<?> to) {
        Intent intent = new Intent(from, to);
        // NEW_TASK + CLEAR_TASK = remove every open screen, then open this one
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }
}
