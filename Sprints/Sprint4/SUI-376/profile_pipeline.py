"""SUI-376: perfis descritivos sobre a base sintética versionada da SUI-374.

Treinamento e inferência são operações em lote. Este módulo não publica API, não
consulta tenants reais e não transforma distância ao centro em probabilidade.
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import platform
import zipfile
from importlib import metadata
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
from sklearn.cluster import KMeans
from sklearn.metrics import adjusted_rand_score, normalized_mutual_info_score, silhouette_score
from sklearn.preprocessing import RobustScaler, StandardScaler
from threadpoolctl import threadpool_limits


SEED = 42
MODEL_VERSION = "sui376-kmeans-1.0.0"
RELEASE_FEATURE_SET = "intensity_diversity"
RELEASE_CLUSTERS = 2
SOURCE_BUNDLE_SHA256 = "404267d05b13c9dd1f2d317e9e545cf10b9a6bba18f9a2661ec84165f3079c20"
KEY = ("company_id", "employee_id", "period")
STATES = {
    "ELIGIBLE", "NO_OBSERVED_USAGE", "INSUFFICIENT_HISTORY", "EMPLOYMENT_STATUS_UNDATED"
}
FEATURE_SETS = {
    "volume": ("request_count_3m", "tokens_per_request_3m", "distinct_tools_3m", "success_rate_3m"),
    "frequency": ("active_days_3m", "tokens_per_request_3m", "distinct_tools_3m", "success_rate_3m"),
    "intensity_diversity": ("tokens_per_request_3m", "distinct_tools_3m", "success_rate_3m"),
    "all_five": (
        "request_count_3m", "active_days_3m", "tokens_per_request_3m",
        "distinct_tools_3m", "success_rate_3m"
    ),
}
FEATURE_TEXT = {
    "request_count_3m": ("mais requisições observadas", "menos requisições observadas"),
    "active_days_3m": ("mais dias de uso", "menos dias de uso"),
    "tokens_per_request_3m": ("mais tokens por requisição", "menos tokens por requisição"),
    "distinct_tools_3m": ("maior diversidade de ferramentas", "menor diversidade de ferramentas"),
    "success_rate_3m": ("maior taxa de sucesso técnico", "menor taxa de sucesso técnico"),
}


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def write_json(path: Path, value: object) -> None:
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2, sort_keys=True) + "\n", encoding="utf-8")


class SourceBundle:
    """Lê somente saídas auditadas do pacote sintético da SUI-374."""

    def __init__(self, path: Path):
        package = path.read_bytes()
        if sha256(package) != SOURCE_BUNDLE_SHA256:
            raise ValueError("O hash do ZIP não corresponde ao pacote sintético auditado da SUI-374.")
        self.archive = zipfile.ZipFile(io.BytesIO(package))
        self.manifest = json.loads(self._member("manifest.json"))
        self.contract = json.loads(self._member("kmeans_feature_contract.json"))
        source = self.manifest.get("source_verification", {})
        if source.get("source_type") != "SYNTHETIC" or self.manifest.get("version") != "1.5.0":
            raise ValueError("A versão ou a procedência sintética da SUI-374 não corresponde ao contrato.")
        strategy = self.contract.get("training_strategy", {}).get("decision")
        if strategy != "ONE_SHARED_REFERENCE_MODEL_TRAINED_ONLY_ON_AUTHORIZED_SYNTHETIC_DEVELOPMENT_DATA":
            raise ValueError("A estratégia de treinamento não corresponde ao contrato da SUI-374.")

    def __enter__(self) -> SourceBundle:
        return self

    def __exit__(self, *_: object) -> None:
        self.archive.close()

    def _member(self, filename: str) -> bytes:
        matches = [n for n in self.archive.namelist() if n.endswith("/" + filename)]
        if len(matches) != 1:
            raise ValueError(f"Arquivo ausente ou duplicado no pacote: {filename}")
        return self.archive.read(matches[0])

    def table(self, filename: str) -> pd.DataFrame:
        expected = self.manifest.get("outputs", {}).get(filename)
        if not expected:
            raise ValueError(f"Saída não registrada no manifesto: {filename}")
        data = self._member(filename)
        if sha256(data) != expected.get("sha256"):
            raise ValueError(f"Hash da saída não corresponde ao manifesto: {filename}")
        frame = pd.read_csv(io.BytesIO(data), dtype={key: "string" for key in KEY})
        if len(frame) != expected.get("rows"):
            raise ValueError(f"Contagem de linhas não corresponde ao manifesto: {filename}")
        return frame


def validate_population(frame: pd.DataFrame) -> None:
    required = set(KEY) | {"profile_status"}
    if not required.issubset(frame.columns):
        raise ValueError(f"Colunas obrigatórias ausentes: {sorted(required - set(frame.columns))}")
    if frame[list(KEY)].isna().any().any() or frame.duplicated(list(KEY)).any():
        raise ValueError("Chaves (company_id, employee_id, period) ausentes ou duplicadas.")
    if frame["profile_status"].isna().any() or not set(frame["profile_status"]).issubset(STATES):
        raise ValueError("Estado de elegibilidade fora do contrato da SUI-374.")
    dates = pd.to_datetime(frame["period"], format="%Y-%m-%d", errors="coerce")
    if dates.isna().any() or (dates.dt.day != 1).any():
        raise ValueError("O período deve ser o primeiro dia de um mês válido.")


def validate_snapshots(population: pd.DataFrame, eligible: pd.DataFrame, period: str) -> None:
    validate_population(population)
    validate_population(eligible)
    if population["period"].nunique() != 1 or population["period"].iloc[0] != period:
        raise ValueError("Período da população não corresponde ao manifesto.")
    if not eligible["profile_status"].eq("ELIGIBLE").all():
        raise ValueError("Snapshot de modelo contém registro inelegível.")
    expected = set(map(tuple, population.loc[population.profile_status.eq("ELIGIBLE"), list(KEY)].itertuples(index=False, name=None)))
    actual = set(map(tuple, eligible[list(KEY)].itertuples(index=False, name=None)))
    if expected != actual:
        raise ValueError("Snapshot de modelo e população elegível divergem.")


def feature_matrix(frame: pd.DataFrame, features: tuple[str, ...]) -> np.ndarray:
    if not set(features).issubset(frame.columns):
        raise ValueError("Features selecionadas ausentes da entrada.")
    numeric = frame[list(features)].apply(pd.to_numeric, errors="coerce")
    values = numeric.to_numpy(dtype=float)
    if not np.isfinite(values).all() or (values < 0).any():
        raise ValueError("Registro elegível com feature ausente ou inválida; inferência interrompida.")
    if "success_rate_3m" in features and (numeric["success_rate_3m"] > 1).any():
        raise ValueError("Taxa de sucesso fora do intervalo [0, 1].")
    for index, name in enumerate(features):
        if name != "success_rate_3m":
            values[:, index] = np.log1p(values[:, index])
    return values


def fit(frame: pd.DataFrame, features: tuple[str, ...], clusters: int, seed: int = SEED) -> dict:
    transformed = feature_matrix(frame, features)
    scaler = StandardScaler().fit(transformed)
    model = KMeans(n_clusters=clusters, random_state=seed, n_init=20).fit(scaler.transform(transformed))
    return {"features": features, "scaler": scaler, "model": model, "version": MODEL_VERSION}


def predict(bundle: dict, frame: pd.DataFrame) -> np.ndarray:
    x = bundle["scaler"].transform(feature_matrix(frame, bundle["features"]))
    return bundle["model"].predict(x)


def score_population(bundle: dict, population: pd.DataFrame) -> pd.DataFrame:
    validate_population(population)
    columns = list(KEY) + ["profile_status", "usage_evidence_band"]
    columns += [name for name in bundle["features"] if name not in columns]
    result = population[columns].copy()
    result["model_version"] = bundle["version"]
    result["profile_id"] = pd.Series(pd.NA, index=result.index, dtype="string")
    eligible = result.profile_status.eq("ELIGIBLE")
    if eligible.any():
        labels = predict(bundle, result.loc[eligible])
        result.loc[eligible, "profile_id"] = [f"P{label + 1:02d}" for label in labels]
    return result


def candidate_report(frame: pd.DataFrame) -> pd.DataFrame:
    validate_population(frame)
    if not frame.profile_status.eq("ELIGIBLE").all():
        raise ValueError("Experimentos exigem apenas registros elegíveis.")
    rows = []
    with threadpool_limits(limits=1):
        for name, features in FEATURE_SETS.items():
            raw = feature_matrix(frame, features)
            x = StandardScaler().fit_transform(raw)
            for clusters in range(2, 6):
                reference = KMeans(n_clusters=clusters, random_state=SEED, n_init=20).fit(x)
                sizes = np.bincount(reference.labels_, minlength=clusters)
                seed_ari = [adjusted_rand_score(reference.labels_, KMeans(
                    n_clusters=clusters, random_state=seed, n_init=20
                ).fit_predict(x)) for seed in (43, 44, 45)]
                sample_ari = []
                for seed in (43, 44, 45):
                    sample = np.random.default_rng(seed).choice(len(x), size=int(0.8 * len(x)), replace=False)
                    sample_scaler = StandardScaler().fit(raw[sample])
                    alternate = KMeans(n_clusters=clusters, random_state=seed, n_init=20).fit(
                        sample_scaler.transform(raw[sample]))
                    sample_ari.append(adjusted_rand_score(
                        reference.labels_, alternate.predict(sample_scaler.transform(raw))))
                rows.append({
                    "feature_set": name, "features": ",".join(features), "clusters": clusters,
                    "silhouette": silhouette_score(x, reference.labels_),
                    "group_sizes": ",".join(map(str, sizes)), "smallest_group": int(sizes.min()),
                    "seed_stability_ari": float(np.mean(seed_ari)),
                    "sample_stability_ari": float(np.mean(sample_ari)),
                    "company_nmi": normalized_mutual_info_score(frame.company_id, reference.labels_),
                })
    return pd.DataFrame(rows)


def cluster_descriptions(bundle: dict, development: pd.DataFrame) -> list[dict]:
    features = bundle["features"]
    medians = development.groupby("profile_id")[list(features)].median()
    overall = development[list(features)].median()
    raw_centers = bundle["scaler"].inverse_transform(bundle["model"].cluster_centers_)
    descriptions = []
    for index in range(bundle["model"].n_clusters):
        profile_id = f"P{index + 1:02d}"
        center = raw_centers[index].copy()
        for position, name in enumerate(features):
            if name != "success_rate_3m":
                center[position] = np.expm1(center[position])
        differences = [(name, float(bundle["model"].cluster_centers_[index, position]))
                       for position, name in enumerate(features)]
        strongest = sorted(differences, key=lambda item: abs(item[1]), reverse=True)[:2]
        phrases = [FEATURE_TEXT[name][0 if value >= 0 else 1] for name, value in strongest]
        descriptions.append({
            "profile_id": profile_id,
            "name": "; ".join(phrases),
            "interpretation": "Comparação descritiva com a referência sintética; não mede competência ou produtividade.",
            "development_size": int((development.profile_id == profile_id).sum()),
            "observed_medians": {name: float(medians.loc[profile_id, name]) for name in features},
            "reference_medians": {name: float(overall[name]) for name in features},
            "inverse_transformed_centroid": {name: float(center[pos]) for pos, name in enumerate(features)},
        })
    return descriptions


def company_distribution(scored: pd.DataFrame, decisions: pd.DataFrame, profiles: list[dict]) -> pd.DataFrame:
    rows = []
    for decision in decisions.itertuples(index=False):
        cohort = scored.loc[(scored.company_id == decision.company_id) & (scored.period == decision.period)]
        if cohort.empty:
            raise ValueError("Empresa/período da decisão não está na população avaliada.")
        eligible = cohort.loc[cohort.profile_status.eq("ELIGIBLE")]
        sufficient = str(decision.sample_sufficient).lower() == "true"
        if sufficient != (len(eligible) >= int(decision.sample_floor_n)):
            raise ValueError("Decisão de supressão diverge da população.")
        if not sufficient:
            rows.append({"company_id": decision.company_id, "period": decision.period,
                         "sample_decision": decision.sample_decision, "profile_id": None,
                         "profile_name": None, "eligible_count": None, "profile_count": None,
                         "profile_share": None})
            continue
        for profile in profiles:
            count = int(eligible.profile_id.eq(profile["profile_id"]).sum())
            rows.append({"company_id": decision.company_id, "period": decision.period,
                         "sample_decision": decision.sample_decision,
                         "profile_id": profile["profile_id"], "profile_name": profile["name"],
                         "eligible_count": len(eligible), "profile_count": count,
                         "profile_share": count / len(eligible)})
    return pd.DataFrame(rows)


def selected_diagnostics(bundle: dict, development: pd.DataFrame, evaluation: pd.DataFrame) -> dict:
    features = bundle["features"]
    x = feature_matrix(development, features)
    x = bundle["scaler"].transform(x)
    base = bundle["model"].labels_
    lower = development[list(features)].quantile(0.01)
    upper = development[list(features)].quantile(0.99)
    mask = ((development[list(features)] >= lower) & (development[list(features)] <= upper)).all(axis=1)
    raw = feature_matrix(development, features)
    trimmed_scaler = StandardScaler().fit(raw[mask])
    with threadpool_limits(limits=1):
        trimmed = KMeans(n_clusters=bundle["model"].n_clusters, random_state=SEED, n_init=20).fit(
            trimmed_scaler.transform(raw[mask]))
        scale_sensitivity = {}
        for name, alternative_x in (
            ("log_without_scaling", raw),
            ("log_then_robust_scaler", RobustScaler().fit_transform(raw)),
        ):
            alternative = KMeans(n_clusters=bundle["model"].n_clusters, random_state=SEED,
                                 n_init=20).fit(alternative_x)
            scale_sensitivity[name] = {
                "assignment_ari_vs_selected": float(adjusted_rand_score(base, alternative.labels_)),
                "silhouette": float(silhouette_score(alternative_x, alternative.labels_)),
                "group_sizes": np.bincount(alternative.labels_).tolist(),
            }
    eval_labels = evaluation.profile_id.dropna()
    publishable_development = development.loc[development.company_id.map(
        development.groupby("company_id").size()).ge(30)]
    publishable_evaluation = evaluation.loc[evaluation.company_id.map(
        evaluation.groupby("company_id").size()).ge(30)]
    return {
        "development_silhouette": float(silhouette_score(x, base)),
        "development_group_sizes": development.profile_id.value_counts().sort_index().to_dict(),
        "evaluation_group_sizes": eval_labels.value_counts().sort_index().to_dict(),
        "profile_context_medians_development": development.groupby("profile_id")[["request_count_3m", "active_days_3m"]].median().to_dict(orient="index"),
        "context_nmi_development": {
            name: float(normalized_mutual_info_score(development[name].fillna("AUSENTE"), base))
            for name in ("company_id", "job_role", "department_name", "industry", "company_size")
        },
        "outlier_sensitivity": {
            "retained_development_rows": int(mask.sum()),
            "full_assignment_ari_after_1_99_percentile_trim": float(adjusted_rand_score(
                base, trimmed.predict(trimmed_scaler.transform(raw)))),
        },
        "scale_sensitivity_development_only": scale_sensitivity,
        "company_profile_shares_development": pd.crosstab(
            publishable_development.company_id, publishable_development.profile_id, normalize="index"
        ).round(4).to_dict(orient="index"),
        "company_profile_shares_evaluation": pd.crosstab(
            publishable_evaluation.company_id, publishable_evaluation.profile_id, normalize="index"
        ).round(4).to_dict(orient="index"),
        "role_profile_counts_development": pd.crosstab(
            development.job_role, development.profile_id
        ).to_dict(orient="index"),
        "department_profile_counts_development": pd.crosstab(
            development.department_name, development.profile_id
        ).to_dict(orient="index"),
        "industry_profile_counts_development": pd.crosstab(
            development.industry, development.profile_id
        ).to_dict(orient="index"),
        "company_size_profile_counts_development": pd.crosstab(
            development.company_size, development.profile_id
        ).to_dict(orient="index"),
    }


def train(source_zip: Path, output: Path, feature_set: str | None, clusters: int | None,
          analyze_only: bool) -> None:
    if not analyze_only and (feature_set, clusters) != (RELEASE_FEATURE_SET, RELEASE_CLUSTERS):
        raise ValueError(f"A versão {MODEL_VERSION} publica somente "
                         f"--feature-set {RELEASE_FEATURE_SET} --clusters {RELEASE_CLUSTERS}. "
                         "Use --analyze-only para comparar candidatos.")
    output.mkdir(parents=True, exist_ok=True)
    with SourceBundle(source_zip) as source:
        development = source.table("model_development_snapshot.csv")
        development_population = source.table("development_population_snapshot.csv")
        validate_snapshots(development_population, development, source.manifest["development_snapshot_period"])
        candidates = candidate_report(development)
        candidates.to_csv(output / "candidate_report.csv", index=False, float_format="%.6f")
        if analyze_only:
            return
        features = FEATURE_SETS[RELEASE_FEATURE_SET]
        with threadpool_limits(limits=1):
            bundle = fit(development, features, RELEASE_CLUSTERS)
        selected = candidates.loc[(candidates.feature_set == RELEASE_FEATURE_SET)
                                  & (candidates.clusters == RELEASE_CLUSTERS)].iloc[0]
        if selected.smallest_group < 30:
            raise ValueError("A escolha produz grupo menor que 30 no desenvolvimento; revisar análise.")
        model_path = output / "model.joblib"
        joblib.dump(bundle, model_path)

        evaluation = source.table("model_evaluation_snapshot.csv")
        evaluation_population = source.table("evaluation_population_snapshot.csv")
        validate_snapshots(evaluation_population, evaluation, source.manifest["evaluation_snapshot_period"])
        if set(development.company_id) & set(evaluation.company_id):
            raise ValueError("Empresas de desenvolvimento e avaliação se sobrepõem.")
        development_scored = score_population(bundle, development_population)
        evaluation_scored = score_population(bundle, evaluation_population)
        development_labeled = development.merge(development_scored[list(KEY) + ["profile_id"]], on=list(KEY), validate="one_to_one")
        evaluation_labeled = evaluation.merge(evaluation_scored[list(KEY) + ["profile_id"]], on=list(KEY), validate="one_to_one")
        profiles = cluster_descriptions(bundle, development_labeled)
        decisions = source.table("company_sample_decisions.csv")
        distribution = company_distribution(
            pd.concat([development_scored, evaluation_scored], ignore_index=True), decisions, profiles
        )
        development_scored.to_csv(output / "development_assignments.csv", index=False)
        evaluation_scored.to_csv(output / "evaluation_assignments.csv", index=False)
        distribution.to_csv(output / "company_distribution.csv", index=False)
        write_json(output / "profile_descriptions.json", profiles)
        diagnostics = selected_diagnostics(bundle, development_labeled, evaluation_labeled)
        diagnostics["selected_candidate"] = selected.to_dict()
        diagnostics["evaluation_used_for_selection"] = False
        diagnostics["conclusion"] = (
            "Descriptive synthetic demonstration only. Assignment changes substantially under "
            "RobustScaler; real-tenant generalization and recommendation value are inconclusive."
        )
        write_json(output / "validation_report.json", diagnostics)
        write_json(output / "artifact_manifest.json", {
            "model_version": MODEL_VERSION, "algorithm": "KMeans", "seed": SEED,
            "features": list(features), "feature_set": RELEASE_FEATURE_SET, "clusters": RELEASE_CLUSTERS,
            "transform": "log1p on selected non-rate features, then StandardScaler fitted on development",
            "source_bundle_sha256": SOURCE_BUNDLE_SHA256,
            "source_dataset_version": source.manifest["version"],
            "source_type": "SYNTHETIC", "model_sha256": sha256(model_path.read_bytes()),
            "development_period": source.manifest["development_snapshot_period"],
            "evaluation_period": source.manifest["evaluation_snapshot_period"],
            "python": platform.python_version(),
            "dependencies": {name: metadata.version(name) for name in ("numpy", "pandas", "scikit-learn", "joblib")},
            "distance_is_probability": False,
            "production_real_tenant_authorization": False,
            "release_scope": "SYNTHETIC_DEMONSTRATION_ONLY",
            "real_tenant_validation": "INCONCLUSIVE",
        })


def score_bundle(model_dir: Path, source_zip: Path, table_name: str, output_csv: Path) -> None:
    manifest = json.loads((model_dir / "artifact_manifest.json").read_text(encoding="utf-8"))
    model_path = model_dir / "model.joblib"
    if sha256(model_path.read_bytes()) != manifest["model_sha256"]:
        raise ValueError("Hash do modelo não corresponde ao manifesto.")
    bundle = joblib.load(model_path)  # Apenas artefato local confiável; joblib executa pickle.
    if bundle["version"] != manifest["model_version"] or list(bundle["features"]) != manifest["features"]:
        raise ValueError("Modelo e manifesto divergentes.")
    allowed = {"collaborator_period_features.csv", "development_population_snapshot.csv",
               "evaluation_population_snapshot.csv"}
    if table_name not in allowed:
        raise ValueError("A inferência aceita apenas painéis auditados da SUI-374.")
    with SourceBundle(source_zip) as source_bundle:
        source = source_bundle.table(table_name)
    output_csv.parent.mkdir(parents=True, exist_ok=True)
    score_population(bundle, source).to_csv(output_csv, index=False)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    training = commands.add_parser("train", help="Compara candidatos e ajusta a escolha no desenvolvimento.")
    training.add_argument("--source-zip", type=Path, required=True)
    training.add_argument("--output-dir", type=Path, required=True)
    training.add_argument("--analyze-only", action="store_true")
    training.add_argument("--feature-set", choices=FEATURE_SETS)
    training.add_argument("--clusters", type=int)
    scoring = commands.add_parser("score", help="Aplica o modelo a um painel sintético auditado da SUI-374.")
    scoring.add_argument("--model-dir", type=Path, required=True)
    scoring.add_argument("--source-zip", type=Path, required=True)
    scoring.add_argument("--table-name", choices=("collaborator_period_features.csv",
                                                   "development_population_snapshot.csv",
                                                   "evaluation_population_snapshot.csv"), required=True)
    scoring.add_argument("--output-csv", type=Path, required=True)
    args = parser.parse_args()
    if args.command == "train":
        train(args.source_zip, args.output_dir, args.feature_set, args.clusters, args.analyze_only)
    else:
        score_bundle(args.model_dir, args.source_zip, args.table_name, args.output_csv)


if __name__ == "__main__":
    main()
