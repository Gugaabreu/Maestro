package espm.qsoftaigovernance.organizacao.domain;

import java.util.Locale;

/**
 * Contrato de espaços removidos das bordas de nomes organizacionais.
 * A mesma lista é usada pelo BTRIM da migration V11, sem depender da versão Unicode do JDK.
 */
public final class NormalizacaoNomeOrganizacional {

    private NormalizacaoNomeOrganizacional() {
    }

    public static String removerEspacosDeBorda(String nome) {
        int inicio = 0;
        int fim = nome.length();
        while (inicio < fim && espacoDeBorda(nome.charAt(inicio))) {
            inicio++;
        }
        while (fim > inicio && espacoDeBorda(nome.charAt(fim - 1))) {
            fim--;
        }
        return nome.substring(inicio, fim);
    }

    public static String normalizar(String nome) {
        return removerEspacosDeBorda(nome).toLowerCase(Locale.ROOT);
    }

    private static boolean espacoDeBorda(char caractere) {
        return espacoAscii(caractere) || espacoUnicodeEmFaixa(caractere) || espacoUnicodeIsolado(caractere);
    }

    private static boolean espacoAscii(char caractere) {
        return caractere >= 0x0009 && caractere <= 0x000D
                || caractere >= 0x001C && caractere <= 0x0020;
    }

    private static boolean espacoUnicodeEmFaixa(char caractere) {
        return caractere >= 0x2000 && caractere <= 0x2006
                || caractere >= 0x2008 && caractere <= 0x200A
                || caractere >= 0x2028 && caractere <= 0x2029;
    }

    private static boolean espacoUnicodeIsolado(char caractere) {
        return caractere == 0x1680 || caractere == 0x205F || caractere == 0x3000;
    }
}
