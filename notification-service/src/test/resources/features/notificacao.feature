# language: pt
Funcionalidade: Notificação do resultado do processamento
  Para saber quando algo deu errado sem ficar olhando a tela
  Como usuário da FIAP X
  Quero receber um e-mail quando o processamento do meu vídeo falhar

  Cenário: Falha no processamento gera e-mail
    Quando o processamento do vídeo "aula.mp4" de "ana@fiapx.com" falha com o motivo "Arquivo corrompido"
    Então "ana@fiapx.com" recebe 1 e-mail com o assunto contendo "Falha"
    E o e-mail informa o motivo "Arquivo corrompido"

  Cenário: Mesmo evento entregue duas vezes gera um único e-mail
    Quando o processamento do vídeo "aula.mp4" de "ana@fiapx.com" falha com o motivo "Arquivo corrompido"
    E o mesmo evento é entregue novamente
    Então "ana@fiapx.com" recebe 1 e-mail com o assunto contendo "Falha"

  Cenário: Vídeo concluído também é avisado
    Quando o processamento do vídeo "aula.mp4" de "ana@fiapx.com" é concluído
    Então "ana@fiapx.com" recebe 1 e-mail com o assunto contendo "pronto"
