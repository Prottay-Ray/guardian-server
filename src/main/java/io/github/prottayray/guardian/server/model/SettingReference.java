package io.github.prottayray.guardian.server.model;

// The path of a setting: a flow, an environment and the setting itself.
public record SettingReference(long flowId, long environmentId, long settingId) {}
