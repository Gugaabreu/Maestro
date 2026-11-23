from __future__ import annotations

import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path

import pandas as pd

ROOT = Path(__file__).resolve().parents[4]
sys.path.insert(0, str(ROOT / "Sprints" / "Sprint4" / "SUI-376"))
sys.path.insert(0, str(ROOT / "Sprints" / "Sprint4" / "SUI-377"))
from profile_pipeline import SourceBundle, score_axes_refresh_panel  # noqa: E402
from publicar_perfis_eixos import inferir_atualizacao, escrever_publicacao  # noqa: E402


SOURCE_ZIP = ROOT / "Sprints" / "Sprint4" / "SUI-374" / "SUI374_PIPELINE_DADOS_FINAL.zip"
MODEL_DIR = ROOT / "Sprints" / "Sprint4" / "SUI-376" / "output"
PERIOD = "2026-10-01"


class ProfileRefreshTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.folder = Path(self.temp.name)
        with SourceBundle(SOURCE_ZIP) as source:
            panel = source.table("collaborator_period_features.csv")
        # Fixture de teste sintético: move uma pequena amostra para uma nova
        # janela; não é uma carga apresentada como dado real nem publicada.
        sample = panel.loc[panel.company_id.eq("C01") & panel.period.eq("2026-07-01")].head(12)
        self.panel = pd.DataFrame({
            "company_id": sample.company_id.astype("string"),
            "employee_id": sample.employee_id.astype("string"),
            "period": PERIOD,
            "department_id": sample.department_id.astype("string"),
            "profile_status": sample.profile_status,
            "usage_evidence_band": sample.usage_evidence_band,
            "tokens_per_request_3m": sample.tokens_per_request_3m,
            "active_days_3m": sample.active_days_3m,
        })
        if len(self.panel) < 2:
            self.fail("A amostra de teste C01 precisa ter pelo menos dois registros.")
        # Inclui um estado não elegível para validar que nenhum perfil é inventado.
        self.panel.loc[self.panel.index[-1], ["profile_status", "usage_evidence_band",
                                                "tokens_per_request_3m", "active_days_3m"]] = [
            "INSUFFICIENT_HISTORY", "NO_REQUESTS", None, None]
        self.panel_path = self.folder / "panel.csv"
        self.panel.to_csv(self.panel_path, index=False)
        panel_bytes = self.panel_path.read_bytes()
        self.provenance_path = self.folder / "provenance.json"
        self.provenance_path.write_text(json.dumps({
            "source_type": "SYNTHETIC", "company_id": "C01", "period": PERIOD,
            "window_start": "2026-08-01", "window_end": "2026-10-31",
            "complete_window": True, "source_description": "fixture sintética de teste",
            "panel_sha256": hashlib.sha256(panel_bytes).hexdigest(),
        }), encoding="utf-8")

    def tearDown(self) -> None:
        self.temp.cleanup()

    def test_refresh_scores_new_period_and_preserves_ineligible_state(self) -> None:
        output = self.folder / "scored"
        score_axes_refresh_panel(MODEL_DIR, self.panel_path, self.provenance_path, output)
        assignments = pd.read_csv(output / "axes_assignments.csv", dtype={"period": "string"})
        self.assertEqual(set(assignments.period), {PERIOD})
        self.assertTrue(assignments.loc[assignments.profile_status.eq("ELIGIBLE"), "profile_id"]
                        .isin({"ER", "EL", "BR", "BL"}).all())
        ineligible = assignments.loc[assignments.profile_status.eq("INSUFFICIENT_HISTORY")].iloc[0]
        self.assertTrue(pd.isna(ineligible.profile_id))
        manifest = json.loads((output / "refresh_manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(manifest["rows"], len(assignments))
        self.assertEqual(manifest["model_version"], "sui376-eixos-2.0.0")

    def test_refresh_refuses_missing_coverage_attestation(self) -> None:
        provenance = json.loads(self.provenance_path.read_text(encoding="utf-8"))
        provenance["complete_window"] = False
        self.provenance_path.write_text(json.dumps(provenance), encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "Janela incompleta"):
            score_axes_refresh_panel(MODEL_DIR, self.panel_path, self.provenance_path,
                                    self.folder / "scored")

    def test_refresh_refuses_modified_panel_hash(self) -> None:
        self.panel_path.write_text(self.panel_path.read_text(encoding="utf-8") + "\n",
                                   encoding="utf-8")
        with self.assertRaisesRegex(ValueError, "Hash do painel"):
            score_axes_refresh_panel(MODEL_DIR, self.panel_path, self.provenance_path,
                                    self.folder / "scored")

    def test_publisher_generates_immutable_transaction_for_new_period(self) -> None:
        output = self.folder / "scored"
        score_axes_refresh_panel(MODEL_DIR, self.panel_path, self.provenance_path, output)
        assignments, cuts = inferir_atualizacao(output)
        sql = self.folder / "publish.sql"
        with sql.open("w", encoding="utf-8", newline="") as stream:
            escrever_publicacao(stream, assignments, cuts)
        content = sql.read_text(encoding="utf-8")
        self.assertIn("BEGIN;", content)
        self.assertIn("Uma versão publicada não pode substituir atribuições anteriores.", content)
        self.assertIn("ON CONFLICT (company_id, employee_id, period, model_version) DO NOTHING", content)
        self.assertIn(PERIOD, content)


if __name__ == "__main__":
    unittest.main()
