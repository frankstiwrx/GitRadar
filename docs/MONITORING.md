# Monitoramento

Perfis e repositórios monitorados, favoritos, intervalos (15/30 min, 1/3/6/12/24 h ou personalizado de 15 min a 7 dias; padrão 1 h). Começa pausado. O agendador verifica a cada 30 s, nunca executa duas sincronizações ao mesmo tempo, reserva parte do limite da API e adia até a renovação quando o orçamento é insuficiente. Falhas usam recuo exponencial e após 3 seguidas pausam o monitoramento. Notificações são internas (em memória). **Fechar a janela encerra o aplicativo e o monitoramento**; não há bandeja, serviço do Windows, tarefa agendada ou início automático.
