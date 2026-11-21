-- Fronteiras dos eixos da geração por eixos (sui376-eixos-2.0.0).
--
-- Cada perfil sai da comparação do valor da pessoa com um corte calculado por
-- empresa e período (quebra natural), ou com o corte de referência quando a
-- coorte tem menos de 30 elegíveis. Guardar o corte permite mostrar à pessoa a
-- que distância ela está da fronteira de cada eixo.
--
-- `boundary` fica na escala original da feature (tokens por chamada, dias com
-- uso), já desfeita a transformação log1p usada no pipeline. É um número da
-- empresa inteira, não de uma pessoa.

CREATE TABLE ai_usage_profile_axis_cuts (
    company_id VARCHAR(64) NOT NULL,
    period DATE NOT NULL,
    model_version VARCHAR(64) NOT NULL,
    feature VARCHAR(32) NOT NULL,
    boundary NUMERIC NOT NULL,
    cut_source VARCHAR(32) NOT NULL,
    eligible_count INTEGER NOT NULL,
    CONSTRAINT pk_ai_usage_profile_axis_cuts
        PRIMARY KEY (company_id, period, model_version, feature),
    CONSTRAINT fk_ai_usage_profile_axis_cuts_tenant
        FOREIGN KEY (company_id) REFERENCES demo_tenants (company_id),
    CONSTRAINT ck_ai_usage_profile_axis_cuts_feature
        CHECK (feature IN ('tokens_per_request_3m', 'active_days_3m')),
    CONSTRAINT ck_ai_usage_profile_axis_cuts_boundary
        CHECK (boundary >= 0),
    CONSTRAINT ck_ai_usage_profile_axis_cuts_source
        CHECK (cut_source IN ('COHORT_NATURAL_BREAK', 'DEVELOPMENT_REFERENCE')),
    CONSTRAINT ck_ai_usage_profile_axis_cuts_eligible
        CHECK (eligible_count >= 0),
    CONSTRAINT ck_ai_usage_profile_axis_cuts_period
        CHECK (EXTRACT(DAY FROM period) = 1)
);
