package io.github.prottayray.guardian.server.enums;

// Why a program cannot ask a person to let it connect. The console gets the name in the address, so names never change.
public enum AgentSignInProblem {
    // Neither registered, nor the address of a description.
    CLIENT_UNKNOWN,
    // The description of the program is at a host that the deployment does not list.
    CLIENT_NOT_ALLOWED,
    // The description could not be read, or does not belong to its address.
    CLIENT_UNREADABLE,
    // The person would be sent to an address that the program did not register, or that is not allowed.
    REDIRECT_NOT_ALLOWED,
    // A mistake in the program.
    REQUEST_INVALID
}
