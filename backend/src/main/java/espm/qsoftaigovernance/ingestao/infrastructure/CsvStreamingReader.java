package espm.qsoftaigovernance.ingestao.infrastructure;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Leitor UTF-8 incremental; mantém em memória somente uma linha do CSV. */
final class CsvStreamingReader {

    void ler(Path arquivo, List<String> cabecalhoEsperado, Consumer<Registro> consumidor) {
        var decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
        try (BufferedReader leitor = new BufferedReader(
                new InputStreamReader(Files.newInputStream(arquivo), decoder), 64 * 1024)) {
            var cabecalhoTexto = leitor.readLine();
            if (cabecalhoTexto == null) throw new CargaInicialException("CSV sem cabeçalho: " + arquivo.getFileName());
            var cabecalho = campos(removerBom(cabecalhoTexto));
            if (!cabecalho.equals(cabecalhoEsperado)) {
                throw new CargaInicialException("Cabeçalho incompatível em " + arquivo.getFileName());
            }
            String texto;
            long numero = 1;
            while ((texto = leitor.readLine()) != null) {
                numero++;
                if (texto.isBlank()) continue;
                var valores = campos(texto);
                if (valores.size() != cabecalho.size()) {
                    throw new CargaInicialException("Quantidade de colunas inválida em " + arquivo.getFileName()
                            + " na linha " + numero);
                }
                var dados = new LinkedHashMap<String, String>();
                for (var indice = 0; indice < cabecalho.size(); indice++) {
                    dados.put(cabecalho.get(indice), valores.get(indice).trim());
                }
                consumidor.accept(new Registro(numero, Map.copyOf(dados)));
            }
        } catch (IOException exception) {
            throw new CargaInicialException("Não foi possível ler " + arquivo.getFileName(), exception);
        }
    }

    private static String removerBom(String texto) {
        return texto.startsWith("\uFEFF") ? texto.substring(1) : texto;
    }

    private static List<String> campos(String linha) {
        var resultado = new ArrayList<String>();
        var campo = new StringBuilder();
        var aspas = false;
        for (var indice = 0; indice < linha.length(); indice++) {
            var atual = linha.charAt(indice);
            if (atual == '"') {
                if (aspas && indice + 1 < linha.length() && linha.charAt(indice + 1) == '"') {
                    campo.append('"');
                    indice++;
                } else {
                    aspas = !aspas;
                }
            } else if (atual == ',' && !aspas) {
                resultado.add(campo.toString());
                campo.setLength(0);
            } else {
                campo.append(atual);
            }
        }
        if (aspas) throw new CargaInicialException("Aspas não fechadas em linha CSV.");
        resultado.add(campo.toString());
        return List.copyOf(resultado);
    }

    record Registro(long linha, Map<String, String> dados) {
        String texto(String campo) {
            var valor = dados.get(campo);
            if (valor == null || valor.isBlank()) throw new CargaInicialException(campo + " é obrigatório na linha " + linha);
            return valor;
        }

        String opcional(String campo) {
            var valor = dados.get(campo);
            return valor == null || valor.isBlank() ? null : valor;
        }
    }
}
