package eu.gangui.hub.settings;

import org.jspecify.annotations.NullMarked;

/**
 * Per-player hub preferences. Persisted by SettingsStore, edited through the
 * settings menu. Every field backs a visible, working behaviour.
 */
@NullMarked
public record HubSettings(Language language, boolean announcements, boolean autoQueue, Density density) {

    public enum Language {
        FR("fr"), EN("en");

        private final String code;

        Language(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }

        public static Language byCode(String code) {
            for (Language lang : values()) {
                if (lang.code.equalsIgnoreCase(code)) return lang;
            }
            return FR;
        }
    }

    public enum Density {
        FULL, REDUCED, OFF
    }

    public static HubSettings defaults() {
        return new HubSettings(Language.FR, true, false, Density.FULL);
    }
}
