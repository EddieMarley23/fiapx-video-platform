# language: pt
Funcionalidade: Cadastro e login de usuários
  Para proteger a plataforma por usuário e senha
  Como usuário da FIAP X
  Quero me cadastrar e obter um token de acesso

  Cenário: Cadastro e login com sucesso
    Dado que não existe usuário com o e-mail "joao@fiapx.com"
    Quando eu me cadastro com nome "João", e-mail "joao@fiapx.com" e senha "senha-segura"
    E faço login com e-mail "JOAO@fiapx.com" e senha "senha-segura"
    Então recebo um token de acesso que identifica o e-mail "joao@fiapx.com"

  Cenário: E-mail já cadastrado
    Dado que já existe um usuário com o e-mail "maria@fiapx.com"
    Quando eu me cadastro com nome "Maria", e-mail "maria@fiapx.com" e senha "senha-segura"
    Então o cadastro é recusado por e-mail duplicado

  Cenário: Senha incorreta
    Dado que já existe um usuário com o e-mail "maria@fiapx.com"
    Quando faço login com e-mail "maria@fiapx.com" e senha "senha-errada"
    Então o login é recusado
