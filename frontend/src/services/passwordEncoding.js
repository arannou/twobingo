// Base64 of a password for the API (TBBUG-021). btoa throws for the characters outside Latin-1 (€, œ, emoji):
// such a password is encoded from its UTF-8 bytes. The others must keep the btoa value, the one of the
// existing accounts.
export const encodePassword = (password) => {
    if (!/[\u0100-\uffff]/.test(password)) {
        return btoa(password);
    }
    const bytes = new TextEncoder().encode(password);
    return btoa(Array.from(bytes, (byte) => String.fromCharCode(byte)).join(''));
};
