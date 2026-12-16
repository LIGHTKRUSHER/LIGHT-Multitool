package com.example.data.privileged;

interface ICommandUserService {
    String executeCommand(String command);
    void destroy();
}
