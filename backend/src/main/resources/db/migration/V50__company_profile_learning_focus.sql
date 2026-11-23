CREATE TABLE company_profile_learning_focus (
    company_id VARCHAR(64) PRIMARY KEY,
    metric_id VARCHAR(12) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by VARCHAR(64) NOT NULL,
    CONSTRAINT fk_profile_learning_focus_company FOREIGN KEY (company_id) REFERENCES companies (company_id),
    CONSTRAINT fk_profile_learning_focus_actor FOREIGN KEY (company_id, updated_by)
        REFERENCES auth_users (company_id, user_id),
    CONSTRAINT ck_profile_learning_focus_metric CHECK (metric_id IN ('NENHUMA', 'MET-04', 'MET-09'))
);
