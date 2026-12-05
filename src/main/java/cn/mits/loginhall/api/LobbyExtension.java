package cn.mits.loginhall.api;

/** Compile-time copy of Login-Hall's extension API; excluded from the output JAR. */
public interface LobbyExtension {
    void onEnable() throws Exception;
    default void onDisable() throws Exception { }
}
