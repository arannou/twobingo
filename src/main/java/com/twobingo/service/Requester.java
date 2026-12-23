package com.twobingo.service;

import com.twobingo.model.User;

/**
 * Who sends a request: a registered user, or an anonymous player known by the guest token
 * of their browser (TB-10), as its hash (TB-24). Exactly one of the two values is set.
 */
public record Requester(User user, String guestTokenHash) {

    public static Requester ofUser(User user) {
        return new Requester(user, null);
    }

    public static Requester ofGuest(String guestTokenHash) {
        return new Requester(null, guestTokenHash);
    }

    public boolean isGuest() {
        return user == null;
    }

    /**
     * True if both requesters are the same person: the same guest token, or the same user id.
     * Used to find the sockets of a player (TB-22).
     */
    public boolean isSamePlayer(Requester other) {
        if (other == null || isGuest() != other.isGuest()) {
            return false;
        }
        if (isGuest()) {
            return guestTokenHash != null && guestTokenHash.equals(other.guestTokenHash());
        }
        return user.getId() != null && user.getId().equals(other.user().getId());
    }
}
