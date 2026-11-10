# Roteiro de homologação e apresentação

## Homologação até 16 de novembro

Use o Compose isolado descrito no [guia](README.md). Registre a data, o SHA, as versões da base e do modelo e os resultados em [aceite.md](aceite.md).

| Passo | Evidência a coletar | Resultado esperado |
| --- | --- | --- |
| Login com colaborador C01 | Tela, papel e sessão autorizada | Retrospectiva pessoal sem seleção arbitrária de colaborador |
| Alterar o mês final | Tela, resposta de perfil e base publicada | C01-E0003 em junho/2025 com histórico insuficiente. Julho/2026 com perfil P01 se o lote publicado inclui essa janela |
| Conferir ação sugerida | Tela, regra, versão, origem e evidências na API | Revisão de uso com origem SUI-377. Exploração do catálogo condicionada à política vigente |
| Administrador C01 | Tela, API e base SUI-378 | 17 de 20 casos com repetição pelo mesmo papel |
| Administrador C05 | Tela, API e base SUI-378 | 8 de 20 casos com repetição e 4 em rota excepcional |
| Administrador C09 | Tela, API e base SUI-378 | Três casos e abstenção. Campos de classificação nulos e nenhuma proposta |
| Acesso entre empresas | Status da requisição direta autorizada apenas na origem | HTTP 403 ao consultar o diagnóstico de outro tenant |
| SUI-312 | Tela e contrato dos indicadores e perfis | Conferir unidade, período, fonte, versão, cobertura e diferenças entre ausência, zero e inconclusão |
| SUI-313 | Checklist manual e registro de defeitos | Conferir teclado, foco, nomes acessíveis, contraste, responsividade e compreensão das mensagens |

## Apresentação de 24 de novembro

1. Apresente o problema de governança de IA e como o Maestro reúne sinais de uso, custo e política em recortes autorizados.
2. Mostre a retrospectiva do colaborador. Explique a janela móvel, a ausência de histórico e as características observadas pelo modelo. Mostre uma sugestão e a origem de suas evidências.
3. Mostre à direção os três resultados do diagnóstico. Explique por que as exceções aparecem separadas e por que a amostra pequena gera abstenção. Apresente a proposta como experimento sujeito a decisão humana.
4. Explique os indicadores pelos metadados vigentes e mostre um caso de dado ausente ou inconclusivo. Separe demonstração sintética, avaliação humana e resultados ainda pendentes.
5. Use a gravação de contingência se a execução ao vivo estiver indisponível. Registre o arquivo e o SHA em [aceite.md](aceite.md). Grave somente contas e dados sintéticos. Oculte credenciais, tokens e campos sensíveis.

O recorte de aceite encerra em 16/11. A preparação da apresentação usa a mesma release.
