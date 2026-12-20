package uz.lexsim.voicecore;

public enum VoiceLanguage {
    RU("ru"),
    UZ("uz"),
    EN("en");

    public final String tag;

    VoiceLanguage(String tag) {
        this.tag = tag;
    }
}
