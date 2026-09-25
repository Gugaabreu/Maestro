CREATE TABLE authorized_ai_models (
    company_id VARCHAR(64) NOT NULL,
    ai_tool_id VARCHAR(64) NOT NULL,
    model_id VARCHAR(64) NOT NULL,
    authorization_status VARCHAR(16) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_authorized_ai_models PRIMARY KEY (company_id, ai_tool_id, model_id),
    CONSTRAINT fk_authorized_ai_models_company FOREIGN KEY (company_id)
        REFERENCES companies (company_id),
    CONSTRAINT fk_authorized_ai_models_model FOREIGN KEY (ai_tool_id, model_id)
        REFERENCES ai_models (ai_tool_id, model_id),
    CONSTRAINT ck_authorized_ai_models_status CHECK (
        authorization_status IN ('AUTORIZADO', 'BLOQUEADO', 'INATIVO')
    )
);

CREATE INDEX ix_authorized_ai_models_lookup
    ON authorized_ai_models (company_id, authorization_status, ai_tool_id, model_id);

-- Converte a aprovação histórica por ferramenta em uma política inicial para todos os
-- modelos então conhecidos. Depois da V20, authorized_ai_models é a fonte operacional
-- do Gateway; approved_ai_tools permanece como histórico/importação legada.
INSERT INTO authorized_ai_models (
    company_id, ai_tool_id, model_id, authorization_status, updated_at
)
SELECT approved.company_id,
       approved.ai_tool_id,
       model.model_id,
       CASE
           WHEN LOWER(approved.approval_status) IN ('aprovado', 'autorizado') THEN 'AUTORIZADO'
           WHEN LOWER(approved.approval_status) = 'bloqueado' THEN 'BLOQUEADO'
           ELSE 'INATIVO'
       END,
       CURRENT_TIMESTAMP
FROM approved_ai_tools approved
JOIN ai_models model ON model.ai_tool_id = approved.ai_tool_id;
