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
    values = numeric.to_numpy(dtype=float, copy=True)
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



# --------------------------------------------------------------------------
# SUI-XXX: perfis por eixos (2 eixos, 4 perfis) — adição à versão k-means.
# O k-means acima permanece intacto e publicável; este modo é independente.
# --------------------------------------------------------------------------

AXES_MODEL_VERSION = "sui376-eixos-2.0.0"
AXES_FEATURES = ("tokens_per_request_3m", "active_days_3m")
AXES_LETTERS = {
    "tokens_per_request_3m": ("E", "B"),
    "active_days_3m": ("R", "L"),
}
AXES_PROFILES = {"ER": "Violoncelo", "EL": "Harpa", "BR": "Violino", "BL": "Flauta"}
AXES_MIN_COHORT = 30
AXES_TEXT = {
    "tokens_per_request_3m": ("pedidos mais longos", "pedidos mais curtos"),
    "active_days_3m": ("uso distribuído em mais dias", "uso concentrado em menos dias"),
}


def axis_columns(frame: pd.DataFrame) -> dict[str, np.ndarray]:
    """Valores transformados dos eixos, com a mesma validação do modo k-means."""
    values = feature_matrix(frame, AXES_FEATURES)
    return {name: values[:, index] for index, name in enumerate(AXES_FEATURES)}


def natural_break(values: np.ndarray, seed: int = SEED) -> float:
    """Ponto de corte de um eixo: fronteira entre os dois agrupamentos naturais."""
    if len(np.unique(values)) < 2:
        return float(values[0]) if len(values) else 0.0
    model = KMeans(n_clusters=2, random_state=seed, n_init=20).fit(values.reshape(-1, 1))
    return float(np.sort(model.cluster_centers_.ravel()).mean())


def fit_axes(development: pd.DataFrame, seed: int = SEED) -> dict:
    """Cortes de referência, usados quando a coorte da empresa é pequena demais."""
    validate_population(development)
    if not development.profile_status.eq("ELIGIBLE").all():
        raise ValueError("Os cortes de referência exigem apenas registros elegíveis.")
    columns = axis_columns(development)
    with threadpool_limits(limits=1):
        reference = {name: natural_break(columns[name], seed) for name in AXES_FEATURES}
    return {
        "features": AXES_FEATURES,
        "reference_cuts": reference,
        "min_cohort": AXES_MIN_COHORT,
        "method": "natural_break_per_company_period",
        "version": AXES_MODEL_VERSION,
    }


def axes_cuts(bundle: dict, population: pd.DataFrame, seed: int = SEED) -> pd.DataFrame:
    """Um corte por empresa e período; coorte pequena herda o corte de referência."""
    validate_population(population)
    eligible = population.loc[population.profile_status.eq("ELIGIBLE")]
    rows = []
    with threadpool_limits(limits=1):
        for (company, period), cohort in eligible.groupby(["company_id", "period"], sort=True):
            columns = axis_columns(cohort)
            big = len(cohort) >= bundle["min_cohort"]
            for name in AXES_FEATURES:
                rows.append({
                    "company_id": company, "period": period, "feature": name,
                    "cut": natural_break(columns[name], seed) if big
                    else bundle["reference_cuts"][name],
                    "cut_source": "COHORT_NATURAL_BREAK" if big else "DEVELOPMENT_REFERENCE",
                    "eligible_count": len(cohort),
                })
    return pd.DataFrame(rows, columns=["company_id", "period", "feature", "cut",
                                       "cut_source", "eligible_count"])


def score_population_axes(bundle: dict, population: pd.DataFrame,
                          cuts: pd.DataFrame | None = None) -> pd.DataFrame:
    """Atribui o perfil de 2 letras. Sem `cuts`, calcula os cortes da própria entrada."""
    validate_population(population)
    if list(bundle["features"]) != list(AXES_FEATURES):
        raise ValueError("Bundle de eixos com features divergentes do contrato.")
    if cuts is None:
        cuts = axes_cuts(bundle, population)
    lookup = {(row.company_id, row.period, row.feature): (row.cut, row.cut_source)
              for row in cuts.itertuples(index=False)}

    columns = list(KEY) + ["profile_status", "usage_evidence_band"]
    columns += [name for name in AXES_FEATURES if name not in columns]
    result = population[columns].copy()
    result["model_version"] = bundle["version"]
    result["profile_id"] = pd.Series(pd.NA, index=result.index, dtype="string")
    for name in AXES_FEATURES:
        result[f"cut_{name}"] = pd.Series(pd.NA, index=result.index, dtype="Float64")
    result["cut_source"] = pd.Series(pd.NA, index=result.index, dtype="string")

    eligible = result.profile_status.eq("ELIGIBLE")
    if not eligible.any():
        return result
    values = axis_columns(result.loc[eligible])
    letters, origem = [], []
    for position, row in enumerate(result.loc[eligible].itertuples(index=False)):
        sigla, fonte = "", None
        for name in AXES_FEATURES:
            key = (row.company_id, row.period, name)
            if key not in lookup:
                raise ValueError(f"Corte ausente para {row.company_id}/{row.period}/{name}.")
            cut, fonte = lookup[key]
            high, low = AXES_LETTERS[name]
            sigla += high if values[name][position] > cut else low
        if sigla not in AXES_PROFILES:
            raise ValueError(f"Sigla fora do contrato: {sigla}.")
        letters.append(sigla)
        origem.append(fonte)
    result.loc[eligible, "profile_id"] = letters
    result.loc[eligible, "cut_source"] = origem
    for name in AXES_FEATURES:
        result.loc[eligible, f"cut_{name}"] = [
            lookup[(row.company_id, row.period, name)][0]
            for row in result.loc[eligible].itertuples(index=False)
        ]
    return result


def axes_descriptions(labeled: pd.DataFrame) -> list[dict]:
    """Descrição neutra de cada perfil; nenhum perfil é melhor que outro."""
    rows = []
    overall = labeled[list(AXES_FEATURES)].median()
    for sigla, instrumento in sorted(AXES_PROFILES.items()):
        cohort = labeled.loc[labeled.profile_id.eq(sigla)]
        phrases = [AXES_TEXT[name][0 if sigla[index] == AXES_LETTERS[name][0] else 1]
                   for index, name in enumerate(AXES_FEATURES)]
        rows.append({
            "profile_id": sigla,
            "instrument": instrumento,
            "name": "; ".join(phrases),
            "interpretation": "Descreve como a pessoa usa IA em relação à própria empresa; "
                              "não mede competência, produtividade nem qualidade.",
            "development_size": int(len(cohort)),
            "observed_medians": {name: (float(cohort[name].median()) if len(cohort) else None)
                                 for name in AXES_FEATURES},
            "reference_medians": {name: float(overall[name]) for name in AXES_FEATURES},
        })
    return rows


def axes_validation(bundle: dict, development: pd.DataFrame, labeled: pd.DataFrame,
                    seed: int = SEED) -> dict:
    """Estabilidade do modo de eixos, nos mesmos moldes do relatório do k-means."""
    columns = axis_columns(development)
    base = labeled.profile_id.to_numpy()

    def siglas_para(cortes: dict[str, float], vals: dict[str, np.ndarray]) -> np.ndarray:
        partes = []
        for name in AXES_FEATURES:
            high, low = AXES_LETTERS[name]
            partes.append(np.where(vals[name] > cortes[name], high, low))
        return np.array(["".join(item) for item in zip(*partes)])

    referencia = siglas_para(bundle["reference_cuts"], columns)
    with threadpool_limits(limits=1):
        semente = {}
        for alternativa in (43, 44, 45):
            cortes = {name: natural_break(columns[name], alternativa) for name in AXES_FEATURES}
            semente[str(alternativa)] = float(
                (siglas_para(cortes, columns) == referencia).mean())
        amostra = {}
        for alternativa in (43, 44, 45):
            escolha = np.random.default_rng(alternativa).choice(
                len(development), int(0.8 * len(development)), replace=False)
            cortes = {name: natural_break(columns[name][escolha], alternativa)
                      for name in AXES_FEATURES}
            amostra[str(alternativa)] = float(
                (siglas_para(cortes, columns) == referencia).mean())
        escala = {}
        for nome, transformacao in (
            ("sem_escalar", lambda v: v),
            ("standard_scaler", lambda v: StandardScaler().fit_transform(v.reshape(-1, 1)).ravel()),
            ("robust_scaler", lambda v: RobustScaler().fit_transform(v.reshape(-1, 1)).ravel()),
        ):
            cortes, vals = {}, {}
            for name in AXES_FEATURES:
                convertido = transformacao(columns[name])
                cortes[name] = natural_break(convertido, seed)
                vals[name] = convertido
            escala[nome] = float((siglas_para(cortes, vals) == referencia).mean())
    tamanhos = labeled.profile_id.value_counts().sort_index()
    return {
        "method": bundle["method"],
        "features": list(AXES_FEATURES),
        "reference_cuts": bundle["reference_cuts"],
        "min_cohort_for_own_cut": bundle["min_cohort"],
        "development_group_sizes": {k: int(v) for k, v in tamanhos.items()},
        "smallest_development_group": int(tamanhos.min()) if len(tamanhos) else 0,
        "axis_spearman_development": float(pd.Series(columns[AXES_FEATURES[0]]).corr(
            pd.Series(columns[AXES_FEATURES[1]]), method="spearman")),
        "seed_stability_agreement": semente,
        "subsample_stability_agreement": amostra,
        "scaler_stability_agreement": escala,
        "release_scope": "SYNTHETIC_DEMONSTRATION_ONLY",
        "real_tenant_validation": "INCONCLUSIVE",
        "conclusion": "Demonstração sintética descritiva. O corte é relativo à própria empresa, "
                      "portanto o perfil pode mudar quando a composição da empresa muda.",
    }


def train_axes(source_zip: Path, output: Path) -> None:
    """Ajusta os cortes de referência e publica os artefatos do modo de eixos."""
    output.mkdir(parents=True, exist_ok=True)
    with SourceBundle(source_zip) as source:
        development = source.table("model_development_snapshot.csv")
        development_population = source.table("development_population_snapshot.csv")
        validate_snapshots(development_population, development,
                           source.manifest["development_snapshot_period"])
        bundle = fit_axes(development)

        panel = source.table("collaborator_period_features.csv")
        cuts = axes_cuts(bundle, panel)
        scored = score_population_axes(bundle, panel, cuts)
        labeled = development.merge(scored[list(KEY) + ["profile_id"]], on=list(KEY),
                                    validate="one_to_one")
        if labeled.profile_id.isna().any():
            raise ValueError("Registro elegível do desenvolvimento ficou sem perfil.")
        profiles = axes_descriptions(labeled)
        menor = min(item["development_size"] for item in profiles)
        if menor < AXES_MIN_COHORT:
            raise ValueError(f"A escolha produz grupo de {menor} no desenvolvimento; revisar análise.")

        model_path = output / "model_axes.joblib"
        joblib.dump(bundle, model_path)
        cuts.to_csv(output / "axes_cuts.csv", index=False)
        scored.to_csv(output / "axes_assignments.csv", index=False)
        write_json(output / "axes_profile_descriptions.json", profiles)
        write_json(output / "axes_validation_report.json",
                   axes_validation(bundle, development, labeled))
        write_json(output / "axes_artifact_manifest.json", {
            "model_version": AXES_MODEL_VERSION,
            "algorithm": "NaturalBreakPerCompanyPeriod",
            "seed": SEED,
            "features": list(AXES_FEATURES),
            "profiles": AXES_PROFILES,
            "min_cohort_for_own_cut": AXES_MIN_COHORT,
            "transform": "log1p nas duas features; corte por quebra natural em cada eixo",
            "source_bundle_sha256": SOURCE_BUNDLE_SHA256,
            "source_dataset_version": source.manifest["version"],
            "source_type": "SYNTHETIC",
            "model_sha256": sha256(model_path.read_bytes()),
            "development_period": source.manifest["development_snapshot_period"],
            "python": platform.python_version(),
            "dependencies": {name: metadata.version(name)
                             for name in ("numpy", "pandas", "scikit-learn", "joblib")},
            "distance_is_probability": False,
            "production_real_tenant_authorization": False,
            "release_scope": "SYNTHETIC_DEMONSTRATION_ONLY",
            "real_tenant_validation": "INCONCLUSIVE",
        })


def score_axes_bundle(model_dir: Path, source_zip: Path, table_name: str,
                      output_csv: Path) -> None:
    """Aplica os cortes publicados a um painel auditado da SUI-374."""
    manifest = json.loads((model_dir / "axes_artifact_manifest.json").read_text(encoding="utf-8"))
    model_path = model_dir / "model_axes.joblib"
    if sha256(model_path.read_bytes()) != manifest["model_sha256"]:
        raise ValueError("Hash do modelo de eixos não corresponde ao manifesto.")
    bundle = joblib.load(model_path)  # Apenas artefato local confiável; joblib executa pickle.
    if bundle["version"] != manifest["model_version"] or list(bundle["features"]) != manifest["features"]:
        raise ValueError("Modelo e manifesto divergentes.")
    allowed = {"collaborator_period_features.csv", "development_population_snapshot.csv",
               "evaluation_population_snapshot.csv"}
    if table_name not in allowed:
        raise ValueError("A inferência aceita apenas painéis auditados da SUI-374.")
    with SourceBundle(source_zip) as source_bundle:
        source = source_bundle.table(table_name)
    published = model_dir / "axes_cuts.csv"
    cuts = pd.read_csv(published, dtype={"company_id": "string", "period": "string"}) \
        if published.exists() else None
    output_csv.parent.mkdir(parents=True, exist_ok=True)
    score_population_axes(bundle, source, cuts).to_csv(output_csv, index=False)


def _load_axes_artifact(model_dir: Path) -> tuple[dict, dict]:
    """Carrega somente o artefato cuja integridade está registrada no manifesto."""
    manifest = json.loads((model_dir / "axes_artifact_manifest.json").read_text(encoding="utf-8"))
    model_path = model_dir / "model_axes.joblib"
    if sha256(model_path.read_bytes()) != manifest.get("model_sha256"):
        raise ValueError("Hash do modelo de eixos não corresponde ao manifesto.")
    bundle = joblib.load(model_path)
    if (bundle.get("version") != manifest.get("model_version")
            or list(bundle.get("features", ())) != manifest.get("features")
            or manifest.get("model_version") != AXES_MODEL_VERSION
            or manifest.get("source_type") != "SYNTHETIC"):
        raise ValueError("Modelo, manifesto e contrato de demonstração sintética divergentes.")
    return bundle, manifest


def score_axes_refresh_panel(model_dir: Path, panel_csv: Path, provenance_json: Path,
                             output_dir: Path) -> None:
    """Pontua um painel sintético novo e gera cortes e manifesto reproduzíveis.

    O painel precisa vir de uma janela trimestral completa explicitamente
    identificada. Este caminho não substitui a inferência auditada da SUI-374.
    """
    panel_bytes = panel_csv.read_bytes()
    provenance = json.loads(provenance_json.read_text(encoding="utf-8"))
    if provenance.get("source_type") != "SYNTHETIC" or provenance.get("company_id") != "C01":
        raise ValueError("A atualização aceita somente dados sintéticos do tenant C01.")
    if provenance.get("complete_window") is not True:
        raise ValueError("Janela incompleta: não é seguro publicar uma classificação trimestral.")
    if sha256(panel_bytes) != provenance.get("panel_sha256"):
        raise ValueError("Hash do painel não corresponde ao manifesto de procedência.")

    panel = pd.read_csv(io.BytesIO(panel_bytes), dtype={key: "string" for key in KEY})
    validate_population(panel)
    required = {"department_id", "usage_evidence_band", *AXES_FEATURES}
    if not required.issubset(panel.columns):
        raise ValueError(f"Colunas ausentes do painel: {sorted(required - set(panel.columns))}.")
    if panel.empty or set(panel.company_id) != {"C01"}:
        raise ValueError("O painel precisa conter colaboradores de C01 e não pode estar vazio.")
    if panel.period.nunique() != 1 or panel.period.iloc[0] != provenance.get("period"):
        raise ValueError("O período do painel deve ser único e corresponder ao manifesto.")
    period = pd.Timestamp(panel.period.iloc[0])
    expected_start = (period - pd.DateOffset(months=2)).replace(day=1).date().isoformat()
    expected_end = (period + pd.offsets.MonthEnd(0)).date().isoformat()
    if (provenance.get("window_start") != expected_start
            or provenance.get("window_end") != expected_end):
        raise ValueError("As datas da janela precisam cobrir os três meses completos do período.")
    if panel.department_id.isna().any() or panel.department_id.astype("string").str.strip().eq("").any():
        raise ValueError("Todo colaborador precisa ter departamento para publicação.")
    if panel.usage_evidence_band.isna().any() or not set(panel.usage_evidence_band).issubset(
            {"NO_REQUESTS", "ONE_REQUEST", "LOW_VOLUME_2_TO_4_REQUESTS", "FIVE_OR_MORE_REQUESTS"}):
        raise ValueError("Faixa de evidência fora do contrato da SUI-374.")

    bundle, model_manifest = _load_axes_artifact(model_dir)
    cuts = axes_cuts(bundle, panel)
    scored = score_population_axes(bundle, panel, cuts)
    scored.insert(3, "department_id", panel.set_index(list(KEY)).loc[
        pd.MultiIndex.from_frame(scored[list(KEY)]), "department_id"].to_numpy())
    if not scored.loc[scored.profile_status.eq("ELIGIBLE"), "profile_id"].notna().all():
        raise ValueError("Há colaborador elegível sem classificação; publicação cancelada.")

    output_dir.mkdir(parents=True, exist_ok=False)
    assignments_path = output_dir / "axes_assignments.csv"
    cuts_path = output_dir / "axes_cuts.csv"
    scored.to_csv(assignments_path, index=False)
    cuts.to_csv(cuts_path, index=False)
    write_json(output_dir / "refresh_manifest.json", {
        "source_type": "SYNTHETIC",
        "company_id": "C01",
        "period": str(period.date()),
        "window_start": expected_start,
        "window_end": expected_end,
        "complete_window": True,
        "source_description": provenance.get("source_description", "").strip(),
        "model_version": bundle["version"],
        "model_sha256": model_manifest["model_sha256"],
        "panel_sha256": sha256(panel_bytes),
        "assignments_sha256": sha256(assignments_path.read_bytes()),
        "cuts_sha256": sha256(cuts_path.read_bytes()),
        "rows": int(len(scored)),
        "eligible_rows": int(scored.profile_status.eq("ELIGIBLE").sum()),
        "profile_changes_are_period_snapshots": True,
    })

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
    axes_training = commands.add_parser("train-axes", help="Ajusta e publica o modo de eixos (4 perfis).")
    axes_training.add_argument("--source-zip", type=Path, required=True)
    axes_training.add_argument("--output-dir", type=Path, required=True)
    axes_scoring = commands.add_parser("score-axes", help="Aplica os cortes publicados do modo de eixos.")
    axes_scoring.add_argument("--model-dir", type=Path, required=True)
    axes_scoring.add_argument("--source-zip", type=Path, required=True)
    axes_scoring.add_argument("--table-name", choices=("collaborator_period_features.csv",
                                                        "development_population_snapshot.csv",
                                                        "evaluation_population_snapshot.csv"), required=True)
    axes_scoring.add_argument("--output-csv", type=Path, required=True)
    refresh = commands.add_parser(
        "score-axes-refresh",
        help="Pontua uma nova janela trimestral sintética C01, sem alterar o fluxo auditado da SUI-374.",
    )
    refresh.add_argument("--model-dir", type=Path, required=True)
    refresh.add_argument("--panel-csv", type=Path, required=True)
    refresh.add_argument("--provenance-json", type=Path, required=True)
    refresh.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    if args.command == "train":
        train(args.source_zip, args.output_dir, args.feature_set, args.clusters, args.analyze_only)
    elif args.command == "train-axes":
        train_axes(args.source_zip, args.output_dir)
    elif args.command == "score-axes":
        score_axes_bundle(args.model_dir, args.source_zip, args.table_name, args.output_csv)
    elif args.command == "score-axes-refresh":
        score_axes_refresh_panel(args.model_dir, args.panel_csv, args.provenance_json, args.output_dir)
    else:
        score_bundle(args.model_dir, args.source_zip, args.table_name, args.output_csv)


if __name__ == "__main__":
    main()
