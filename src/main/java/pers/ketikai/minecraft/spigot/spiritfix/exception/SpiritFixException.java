package pers.ketikai.minecraft.spigot.spiritfix.exception;

public class SpiritFixException extends RuntimeException {
    private static final long serialVersionUID = -1893640453613698578L;

    public SpiritFixException() {
    }

    public SpiritFixException(String message) {
        super(message);
    }

    public SpiritFixException(String message, Throwable cause) {
        super(message, cause);
    }

    public SpiritFixException(Throwable cause) {
        super(cause);
    }

    protected SpiritFixException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }
}
