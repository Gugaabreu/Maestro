"""Behavioral checks for the two-axis (four-profile) mode."""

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
    AXES_FEATURES, AXES_MIN_COHORT, AXES_MODEL_VERSION, AXES_PROFILES, KEY,
    SourceBundle, axes_cuts, fit, fit_axes, score_axes_bundle,
    score_population_axes, train_axes,
)

REPO_ROOT = Path(__file__).resolve().parents[4]
SOURCE_ZIP = Path(os.environ.get(
    "SUI374_SOURCE_ZIP",
    REPO_ROOT / "Sprints" / "Sprint4" / "SUI-374" / "SUI374_PIPELINE_DADOS_FINAL.zip",
))


class AxesPipelineTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.temp = tempfile.TemporaryDirectory()
        cls.output = Path(cls.temp.name)
        train_axes(SOURCE_ZIP, cls.output)
        cls.bundle = joblib.load(cls.output / "model_axes.joblib")
        cls.cuts = pd.read_csv(cls.output / "axes_cuts.csv",
                               dtype={"company_id": "string", "period": "string"})
        with SourceBundle(SOURCE_ZIP) as source:
            cls.development = source.table("model_development_snapshot.csv")
            cls.population = source.table("development_population_snapshot.csv")
            cls.panel = source.table("collaborator_period_features.csv")

    @classmethod
    def tearDownClass(cls) -> None:
        cls.temp.cleanup()

    def test_publishes_exactly_four_profiles_above_the_minimum(self) -> None:
        profiles = json.loads((self.output / "axes_profile_descriptions.json").read_text(encoding="utf-8"))
        self.assertEqual({item["profile_id"] for item in profiles}, set(AXES_PROFILES))
        for item in profiles:
            self.assertGreaterEqual(item["development_size"], AXES_MIN_COHORT)
            self.assertEqual(item["instrument"], AXES_PROFILES[item["profile_id"]])

    def test_profile_id_fits_the_published_column_width(self) -> None:
        for sigla in AXES_PROFILES:
            self.assertLessEqual(len(sigla), 3)

    def test_cut_is_computed_per_company_and_period(self) -> None:
        own = self.cuts.loc[self.cuts.cut_source.eq("COHORT_NATURAL_BREAK")]
        c01 = own.loc[own.company_id.eq("C01") & own.feature.eq(AXES_FEATURES[0])]
        self.assertGreater(c01.period.nunique(), 1)
        self.assertGreater(c01.cut.nunique(), 1, "o corte deveria acompanhar a empresa ao longo do tempo")

    def test_small_cohort_falls_back_to_the_reference_cut(self) -> None:
        small = self.cuts.loc[self.cuts.eligible_count < AXES_MIN_COHORT]
        self.assertFalse(small.empty)
        self.assertTrue(small.cut_source.eq("DEVELOPMENT_REFERENCE").all())
        for feature, group in small.groupby("feature"):
            np.testing.assert_allclose(group.cut.to_numpy(),
                                       self.bundle["reference_cuts"][feature])

    def test_published_cuts_make_one_person_match_the_batch(self) -> None:
        batch = score_population_axes(self.bundle, self.panel, self.cuts)
        graded = batch.loc[batch.profile_id.notna()]
        for _, row in graded.head(5).iterrows():
            one = self.panel.loc[(self.panel.company_id == row.company_id)
                                 & (self.panel.employee_id == row.employee_id)
                                 & (self.panel.period == row.period)]
            alone = score_population_axes(self.bundle, one, self.cuts).iloc[0]
            self.assertEqual(alone.profile_id, row.profile_id)

    def test_person_without_history_gets_no_invented_profile(self) -> None:
        person = self.population.loc[self.population.profile_status.eq("INSUFFICIENT_HISTORY")].head(1)
        scored = score_population_axes(self.bundle, person, self.cuts)
        self.assertEqual(scored.iloc[0].profile_status, "INSUFFICIENT_HISTORY")
        self.assertTrue(pd.isna(scored.iloc[0].profile_id))

    def test_assignment_survives_a_change_of_scaler(self) -> None:
        report = json.loads((self.output / "axes_validation_report.json").read_text(encoding="utf-8"))
        for scaler, agreement in report["scaler_stability_agreement"].items():
            self.assertEqual(agreement, 1.0, f"o escalador {scaler} mudou atribuições")

    def test_missing_feature_does_not_become_zero_or_a_profile(self) -> None:
        person = self.development.head(1).copy()
        person.loc[:, "active_days_3m"] = float("nan")
        with self.assertRaisesRegex(ValueError, "feature ausente"):
            score_population_axes(self.bundle, person, self.cuts)

    def test_scoring_rejects_an_unapproved_table(self) -> None:
        with self.assertRaisesRegex(ValueError, "painéis auditados"):
            score_axes_bundle(self.output, SOURCE_ZIP, "other.csv", self.output / "other.csv")

    def test_manifest_keeps_the_synthetic_demonstration_scope(self) -> None:
        manifest = json.loads((self.output / "axes_artifact_manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(manifest["model_version"], AXES_MODEL_VERSION)
        self.assertEqual(manifest["source_type"], "SYNTHETIC")
        self.assertFalse(manifest["production_real_tenant_authorization"])
        self.assertEqual(manifest["real_tenant_validation"], "INCONCLUSIVE")

    def test_axes_mode_does_not_disturb_the_published_kmeans_model(self) -> None:
        published = Path(__file__).resolve().parents[1] / "output" / "model.joblib"
        if not published.exists():
            self.skipTest("modelo k-means publicado indisponível")
        reference = joblib.load(published)
        again = fit(self.development, reference["features"], reference["model"].n_clusters)
        np.testing.assert_array_equal(again["model"].labels_, reference["model"].labels_)

    def test_reference_cuts_are_reproducible(self) -> None:
        again = fit_axes(self.development)
        self.assertEqual(again["reference_cuts"], self.bundle["reference_cuts"])
        self.assertEqual(again["version"], AXES_MODEL_VERSION)

    def test_every_eligible_person_in_the_panel_receives_a_profile(self) -> None:
        scored = score_population_axes(self.bundle, self.panel, self.cuts)
        eligible = scored.loc[scored.profile_status.eq("ELIGIBLE")]
        self.assertFalse(eligible.empty)
        self.assertTrue(eligible.profile_id.notna().all())
        self.assertTrue(set(eligible.profile_id).issubset(set(AXES_PROFILES)))
        self.assertEqual(list(KEY), ["company_id", "employee_id", "period"])


if __name__ == "__main__":
    unittest.main()
