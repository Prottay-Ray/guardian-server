-- A token can also be limited to single flows. It reaches a flow that is listed here, or whose project is listed.
CREATE TABLE agent_token_flow (
    token_id BIGINT NOT NULL REFERENCES agent_token (id) ON DELETE CASCADE,
    flow_id BIGINT NOT NULL REFERENCES flow (id) ON DELETE CASCADE,
    PRIMARY KEY (token_id, flow_id)
);
CREATE INDEX idx_agent_token_flow_flow ON agent_token_flow (flow_id);

-- Such a token also reaches single flows of projects that its person is not in. Without it, a token whose only project
-- or flow is deleted reaches nothing.
-- Safe for the previous release: there is none.
ALTER TABLE agent_token RENAME COLUMN all_projects TO all_flows;
