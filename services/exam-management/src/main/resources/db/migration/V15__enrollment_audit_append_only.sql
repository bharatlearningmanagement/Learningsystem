CREATE TRIGGER trg_enrollment_audit_append_only
    BEFORE UPDATE OR DELETE ON enrollment_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();
