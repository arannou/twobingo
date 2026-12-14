package com.twobingo.service;

import com.twobingo.model.User;

/**
 * Who sends a request: a registered user, or an anonymous player known by the guest token
 * of their browser (TB-10). Exactly one of the two values is set.
 */
public record Requester(User user, String guestToken) {

    public static Requester ofUser(User user) {
        return new Requester(user, null);
    }

    public static Requester ofGuest(String guestToken) {
        return new Requester(null, guestToken);
    }

    public boolean isGuest() {
        return user == null;
    }
}
