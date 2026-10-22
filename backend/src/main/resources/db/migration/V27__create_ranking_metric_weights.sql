CREATE TABLE ranking_metric_weights (
    company_id VARCHAR(64) PRIMARY KEY,
    met03_weight SMALLINT NOT NULL,
    met04_weight SMALLINT NOT NULL,
    met09_weight SMALLINT NOT NULL,
    CONSTRAINT fk_ranking_metric_weights_company
        FOREIGN KEY (company_id) REFERENCES companies (company_id),
    CONSTRAINT ck_ranking_met03_weight CHECK (met03_weight BETWEEN 1 AND 5),
    CONSTRAINT ck_ranking_met04_weight CHECK (met04_weight BETWEEN 1 AND 5),
    CONSTRAINT ck_ranking_met09_weight CHECK (met09_weight BETWEEN 1 AND 5)
);
