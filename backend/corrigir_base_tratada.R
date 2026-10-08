#!/usr/bin/env Rscript

# Recria R_Exportado a partir da base original com regras auditáveis.
# Execute no diretório backend: Rscript corrigir_base_tratada.R

backend_dir <- "C:/Users/rodrigo.neiland/OneDrive - ESPM/Documentos/ESPM/4sem/Projeto-Integrado-IV/backend"
source_dir <- file.path(backend_dir, "synthetic_ai_usage_dataset", "csv")
target_dir <- file.path(backend_dir, "R_Exportado")
backup_dir <- file.path(backend_dir, "R_Exportado_backup_pre_correcao")

if (!dir.exists(source_dir) || !dir.exists(target_dir)) {
  stop("As pastas da base original ou tratada não foram encontradas.")
}

if (dir.exists(backup_dir)) {
  stop("A cópia de segurança já existe: ", backup_dir,
       ". Revise-a antes de executar novamente.")
}

setwd(backend_dir)
dir.create(backup_dir, recursive = TRUE)
file.copy(
  list.files(target_dir, full.names = TRUE, all.files = TRUE, no.. = TRUE),
  backup_dir,
  recursive = TRUE,
  copy.date = TRUE
)

read_table <- function(file_name) {
  read.csv(
    file.path(source_dir, file_name),
    stringsAsFactors = FALSE,
    na.strings = c("", "NA"),
    check.names = FALSE
  )
}

write_table <- function(data, file_name) {
  write.csv(
    data,
    file.path(target_dir, file_name),
    row.names = FALSE,
    na = "",
    fileEncoding = "UTF-8"
  )
}

csv_files <- list.files(source_dir, pattern = "\\.csv$", full.names = FALSE)
tables <- setNames(lapply(csv_files, read_table), sub("\\.csv$", "", csv_files))

# Custo: a versão tratada passa a usar USD como valor canônico, sem perder origem.
billing <- tables$ai_billing
billing$total_cost_original <- billing$total_cost
billing$currency_original <- billing$currency
billing$exchange_rate_to_usd <- ifelse(
  billing$currency_original == "BRL", 0.20,
  ifelse(billing$currency_original == "EUR", 1.10,
         ifelse(billing$currency_original == "USD", 1.00, NA_real_))
)

if (any(is.na(billing$exchange_rate_to_usd))) {
  stop("Há moeda sem taxa de conversão definida.")
}

billing$total_cost_usd <- billing$total_cost_original * billing$exchange_rate_to_usd
billing$amount_normalized <- billing$total_cost_usd
billing$total_cost <- billing$total_cost_usd
billing$currency <- "USD"
billing$billing_month <- paste0(billing$billing_month, "-01")
tables$ai_billing <- billing

# Modelos de licença fixa não têm preço por token: o NA é preservado.
models <- tables$ai_models
models$tipo_cobranca <- ifelse(
  is.na(models$input_price_usd_per_1k_tokens) & is.na(models$output_price_usd_per_1k_tokens),
  "LICENCA_FIXA",
  "POR_TOKEN"
)
tables$ai_models <- models

# Ferramentas: padroniza o texto e deriva corretamente a natureza da licença.
tools <- tables$ai_tools
tools$licensing_type <- toupper(trimws(tools$licensing_type))
tools$is_subscription <- grepl(
  "ASSINATURA|SUBSCRIPTION|LICENCA[ _]FIXA|LICENSE[ _]FIXED",
  tools$licensing_type
)
tables$ai_tools <- tools

# Latência, nota e revisão: ausência continua sendo ausência.
logs <- tables$ai_usage_logs
logs$latency_available <- !is.na(logs$latency_ms)
tables$ai_usage_logs <- logs

training <- tables$training_records
training$score_available <- !is.na(training$score)
tables$training_records <- training

pull_requests <- tables$pull_requests
pull_requests$review_count_available <- !is.na(pull_requests$review_count)
tables$pull_requests <- pull_requests

# Adoção: usa os logs de IA, não a existência de departamento.
employees <- tables$employees
employees$usa_ia <- employees$employee_id %in% unique(logs$employee_id[!is.na(logs$employee_id)])
tables$employees <- employees

# Departamento e lista de permissões usam a mesma forma canônica.
normalizar_departamento <- function(value) {
  toupper(trimws(gsub("\\s+", " ", value)))
}

normalizar_lista_departamentos <- function(value) {
  if (is.na(value) || trimws(value) == "") {
    return(NA_character_)
  }

  if (toupper(trimws(value)) == "TODOS OS DEPARTAMENTOS") {
    return("TODOS OS DEPARTAMENTOS")
  }

  items <- unlist(strsplit(value, "[;,]"))
  items <- normalizar_departamento(items)
  items <- unique(items[items != ""])
  paste(items, collapse = "; ")
}

departments <- tables$departments
departments$department_name <- normalizar_departamento(departments$department_name)
tables$departments <- departments

approved <- tables$approved_ai_tools
approved$allowed_departments <- vapply(
  approved$allowed_departments,
  normalizar_lista_departamentos,
  character(1)
)
tables$approved_ai_tools <- approved

# Regrava as 17 tabelas tratadas.
for (file_name in csv_files) {
  table_name <- sub("\\.csv$", "", file_name)
  write_table(tables[[table_name]], file_name)
}

# Validações mínimas antes de concluir.
for (file_name in csv_files) {
  original <- read_table(file_name)
  corrected <- read.csv(
    file.path(target_dir, file_name),
    stringsAsFactors = FALSE,
    na.strings = c("", "NA"),
    check.names = FALSE
  )

  if (nrow(original) != nrow(corrected)) {
    stop("A contagem de linhas mudou em ", file_name)
  }
}

if (!all(tables$ai_billing$currency == "USD")) {
  stop("A normalização de moeda falhou.")
}

if (sum(tables$ai_tools$is_subscription) != 10) {
  stop("A classificação de assinaturas não produziu as 10 ferramentas esperadas.")
}

expected_usage <- tables$employees$employee_id %in% unique(logs$employee_id)
if (!identical(tables$employees$usa_ia, expected_usage)) {
  stop("A flag usa_ia não corresponde aos logs.")
}

cat("Base tratada corrigida com sucesso.\n")
cat("Backup preservado em: ", backup_dir, "\n", sep = "")
