package com.agyphone.assistant.shizuku;

interface IUserShellService {
    void destroy() = 16777114;
    String exec(String command, long timeoutMs) = 1;
}
