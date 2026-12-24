package io.github.prottayray.guardian.server.model;

public record EmailMessage(String recipient, String subject, String html, String text) {

    @Override
    public String toString() {
        return "EmailMessage[subject=" + subject + "]";
    }
}
