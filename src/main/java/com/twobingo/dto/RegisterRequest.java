package com.twobingo.dto;

/**
 * Body of POST /users/register. An anonymous player can link their past games (TB-10):
 * guestToken is the token of their browser and pseudo the pseudo they played with.
 */
public class RegisterRequest {

    private String username;
    private String password;
    private String guestToken;
    private String pseudo;

    public RegisterRequest() {
    }

    public RegisterRequest(String username, String password, String guestToken, String pseudo) {
        this.username = username;
        this.password = password;
        this.guestToken = guestToken;
        this.pseudo = pseudo;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getGuestToken() {
        return guestToken;
    }

    public void setGuestToken(String guestToken) {
        this.guestToken = guestToken;
    }

    public String getPseudo() {
        return pseudo;
    }

    public void setPseudo(String pseudo) {
        this.pseudo = pseudo;
    }
}
