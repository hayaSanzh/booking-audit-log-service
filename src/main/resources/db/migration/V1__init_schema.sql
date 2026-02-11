-- V1__init_schema.sql
-- Initial schema for Audit Log Service
-- Append-only audit events table

-- ===========================================
-- AUDIT_EVENTS TABLE (append-only)
-- ===========================================
CREATE TABLE audit_events (
    -- Primary key
    id              BIGSERIAL PRIMARY KEY,
    
    -- Event identification (for idempotency)
    event_id        UUID NOT NULL,
    
    -- When the event occurred (from source system)
    occurred_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    
    -- Source service name
    service         VARCHAR(100) NOT NULL,
    
    -- Actor information (who performed the action)
    actor_user_id   UUID,
    actor_email     VARCHAR(255),
    actor_role      VARCHAR(50),
    
    -- Action performed
    action          VARCHAR(100) NOT NULL,
    
    -- Entity affected
    entity_type     VARCHAR(100) NOT NULL,
    entity_id       VARCHAR(255) NOT NULL,
    
    -- Correlation ID for distributed tracing
    correlation_id  VARCHAR(255),
    
    -- Request metadata
    ip              VARCHAR(45),  -- IPv6 max length
    user_agent      TEXT,
    
    -- Full event payload as JSONB
    payload         JSONB NOT NULL,
    
    -- Record creation timestamp (when stored in audit DB)
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- ===========================================
-- INDEXES
-- ===========================================

-- Unique constraint for idempotency (reject duplicate events)
CREATE UNIQUE INDEX idx_audit_events_event_id 
    ON audit_events(event_id);

-- Index for time-based queries (most common filter)
CREATE INDEX idx_audit_events_occurred_at 
    ON audit_events(occurred_at DESC);

-- Index for actor queries
CREATE INDEX idx_audit_events_actor_user_id 
    ON audit_events(actor_user_id) 
    WHERE actor_user_id IS NOT NULL;

-- Composite index for entity queries
CREATE INDEX idx_audit_events_entity 
    ON audit_events(entity_type, entity_id);

-- Index for action filtering
CREATE INDEX idx_audit_events_action 
    ON audit_events(action);

-- Index for service filtering
CREATE INDEX idx_audit_events_service 
    ON audit_events(service);

-- Composite index for common query pattern
CREATE INDEX idx_audit_events_service_occurred 
    ON audit_events(service, occurred_at DESC);

-- ===========================================
-- COMMENTS
-- ===========================================
COMMENT ON TABLE audit_events IS 'Append-only audit log storage. No updates or deletes allowed.';
COMMENT ON COLUMN audit_events.event_id IS 'Unique event identifier from source system (for idempotency)';
COMMENT ON COLUMN audit_events.occurred_at IS 'When the event actually occurred (from source)';
COMMENT ON COLUMN audit_events.created_at IS 'When the event was stored in audit DB';
COMMENT ON COLUMN audit_events.payload IS 'Complete original event as JSON';
