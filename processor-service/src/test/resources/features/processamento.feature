# language: pt
Funcionalidade: Processamento de vídeos
  Para entregar ao usuário as imagens do vídeo
  Como worker de processamento da FIAP X
  Quero extrair os frames, gerar o .zip e informar o andamento

  Cenário: Vídeo válido gera o .zip com os frames
    Dado um vídeo válido que gera 5 frames na fila
    Quando o worker processa o vídeo
    Então são publicados os status "PROCESSING, COMPLETED"
    E o .zip com 5 frames fica disponível no storage

  Cenário: Vídeo corrompido é marcado como falha e o usuário é avisado
    Dado um vídeo corrompido na fila
    Quando o worker processa o vídeo
    Então são publicados os status "PROCESSING, FAILED"
    E o motivo da falha é informado com o e-mail do dono do vídeo

  Cenário: Vídeo que esgotou as tentativas é marcado como falha
    Dado um vídeo válido que gera 5 frames na fila
    Quando o vídeo esgota as tentativas e cai na fila de mensagens mortas
    Então são publicados os status "FAILED"
