"""Behavioral checks for the SUI-376 synthetic profile pipeline."""

from __future__ import annotations

import json
import os
import sys
import tempfile
import unittest
from pathlib import Path

import joblib
import numpy as np
import pandas as pd

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from profile_pipeline import (  # noqa: E402
    SourceBundle, fit, score_bundle, score_population, train,
)


REPO_ROOT = Path(__file__).resolve().parents[4]
SOURCE_ZIP = Path(os.environ.get(
    "SUI374_SOURCE_ZIP",
    REPO_ROOT / "Sprints" / "Sprint4" / "SUI-374" / "SUI374_PIPELINE_DADOS_FINAL.zip",
))


class ProfilePipelineTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.temp = tempfile.TemporaryDirectory()
        cls.output = Path(cls.temp.name)
        train(SOURCE_ZIP, cls.output, "intensity_diversity", 2, False)
        cls.model = joblib.load(cls.output / "model.joblib")
        with SourceBundle(SOURCE_ZIP) as source:
            cls.development = source.table("model_development_snapshot.csv")
            cls.evaluation = source.table("model_evaluation_snapshot.csv")
            cls.population = source.table("development_population_snapshot.csv")

    @classmethod
    def tearDownClass(cls) -> None:
        cls.temp.cleanup()

    def test_model_uses_development_only_and_is_reproducible(self) -> None:
        self.assertEqual(len(self.development), 713)
        self.assertEqual(len(self.evaluation), 279)
        self.assertFalse(set(self.development.company_id) & set(self.evaluation.company_id))
        second = fit(self.development, self.model["features"], 2)
        np.testing.assert_allclose(second["model"].cluster_centers_,
                                   self.model["model"].cluster_centers_, rtol=0, atol=1e-12)
        np.testing.assert_array_equal(second["model"].labels_, self.model["model"].labels_)
        manifest = json.loads((self.output / "artifact_manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(manifest["source_type"], "SYNTHETIC")
        self.assertFalse(manifest["production_real_tenant_authorization"])
        self.assertEqual(manifest["real_tenant_validation"], "INCONCLUSIVE")
        report = json.loads((self.output / "validation_report.json").read_text(encoding="utf-8"))
        self.assertFalse(report["evaluation_used_for_selection"])

    def test_two_profiles_can_occur_inside_one_company(self) -> None:
        assignments = pd.read_csv(self.output / "development_assignments.csv")
        company = assignments.loc[(assignments.company_id == "C01") &
                                  (assignments.profile_status == "ELIGIBLE")]
        self.assertEqual(company.profile_id.nunique(), 2)
        self.assertEqual(company.period.nunique(), 1)

    def test_same_local_employee_id_in_different_tenants_stays_separate(self) -> None:
        people = self.development.loc[self.development.company_id.isin(["C01", "C06"])]
        people = people.groupby("company_id", group_keys=False).head(1).copy()
        people.loc[:, "employee_id"] = "E-LOCAL-001"
        scored = score_population(self.model, people)
        self.assertEqual(len(scored), 2)
        self.assertEqual(set(scored.company_id), {"C01", "C06"})
        self.assertEqual(set(scored.employee_id), {"E-LOCAL-001"})
        self.assertTrue(scored.profile_id.notna().all())
        for company, person in people.groupby("company_id"):
            isolated = score_population(self.model, person).iloc[0]
            in_batch = scored.loc[scored.company_id.eq(company)].iloc[0]
            self.assertEqual(in_batch.profile_id, isolated.profile_id)

    def test_new_employee_without_history_has_no_invented_profile(self) -> None:
        person = self.population.loc[self.population.profile_status.eq("INSUFFICIENT_HISTORY")].head(1)
        scored = score_population(self.model, person)
        self.assertEqual(scored.iloc[0].profile_status, "INSUFFICIENT_HISTORY")
        self.assertTrue(pd.isna(scored.iloc[0].profile_id))

    def test_employee_can_receive_profile_in_later_period(self) -> None:
        with SourceBundle(SOURCE_ZIP) as source:
            panel = source.table("collaborator_period_features.csv")
        before = panel.loc[panel.profile_status.eq("INSUFFICIENT_HISTORY")]
        after = panel.loc[panel.profile_status.eq("ELIGIBLE")]
        matching = before.merge(after, on=["company_id", "employee_id"], suffixes=("_before", "_after"))
        matching = matching.loc[matching.period_before < matching.period_after]
        self.assertFalse(matching.empty)
        example = matching.iloc[0]
        rows = panel.loc[(panel.company_id == example.company_id) &
                         (panel.employee_id == example.employee_id) &
                         (panel.period.isin([example.period_before, example.period_after]))]
        scored = score_population(self.model, rows)
        self.assertTrue(pd.isna(scored.loc[scored.period.eq(example.period_before), "profile_id"].iloc[0]))
        self.assertTrue(pd.notna(scored.loc[scored.period.eq(example.period_after), "profile_id"].iloc[0]))

    def test_small_company_distribution_is_suppressed(self) -> None:
        distribution = pd.read_csv(self.output / "company_distribution.csv")
        suppressed = distribution.loc[distribution.company_id.eq("C03")].iloc[0]
        self.assertTrue(pd.isna(suppressed.profile_id))
        self.assertTrue(pd.isna(suppressed.eligible_count))
        published = distribution.loc[distribution.company_id.eq("C01")]
        self.assertEqual(int(published.profile_count.sum()), 268)
        report = json.loads((self.output / "validation_report.json").read_text(encoding="utf-8"))
        self.assertNotIn("C03", report["company_profile_shares_development"])
        self.assertIn("C01", report["company_profile_shares_development"])

    def test_missing_feature_does_not_become_zero_or_a_profile(self) -> None:
        person = self.development.head(1).copy()
        person.loc[:, "tokens_per_request_3m"] = float("nan")
        with self.assertRaisesRegex(ValueError, "feature ausente"):
            score_population(self.model, person)

    def test_score_command_rejects_unapproved_table(self) -> None:
        with self.assertRaisesRegex(ValueError, "painéis auditados"):
            score_bundle(self.output, SOURCE_ZIP, "other.csv", self.output / "other.csv")

    def test_repackaged_source_is_rejected_even_with_valid_internal_manifest(self) -> None:
        modified = self.output / "modified-source.zip"
        # ZIP readers accept trailing bytes; the internal CSV hashes still match.
        modified.write_bytes(SOURCE_ZIP.read_bytes() + b"repackaged")
        with self.assertRaisesRegex(ValueError, "hash do ZIP"):
            score_bundle(self.output, modified, "collaborator_period_features.csv", self.output / "repackaged.csv")

    def test_release_version_cannot_publish_another_configuration(self) -> None:
        output = self.output / "alternative-model"
        with self.assertRaisesRegex(ValueError, "publica somente"):
            train(SOURCE_ZIP, output, "intensity_diversity", 3, False)
        self.assertFalse(output.exists())


if __name__ == "__main__":
    unittest.main()
