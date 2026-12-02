/*==============================================================================
  V14 - BLOQUEO_LOGIN: limite de intentos fallidos de inicio de sesion
  ------------------------------------------------------------------------------
  Tras 7 claves incorrectas consecutivas (dentro de una ventana de 15 minutos)
  la cuenta queda bloqueada 15 minutos. Ambos valores son configurables
  (soem.seguridad.login.*, ver AutenticacionServicio).

  Tabla propia en lugar de columnas en PERS_USUA: PERS_USUA tiene el trigger
  trg_marca_modificacion, y cada intento fallido quedaria registrado como una
  modificacion del usuario (USUARI_MODI/FECHA_HORA_MODI). Sin columnas de
  auditoria, igual que REFRESH_TOKEN.

  Una fila por persona con intentos recientes; se elimina al iniciar sesion
  correctamente. El contador se actualiza con INSERT ... ON CONFLICT para que
  dos intentos simultaneos no se pisen.
==============================================================================*/

CREATE TABLE bloqueo_login (
   persona_id               INT4                       not null,
   intentos_fallidos        INT4                       not null,
   fecha_hora_ultimo_fallo  TIMESTAMP WITH TIME ZONE   not null,
   bloqueado_hasta          TIMESTAMP WITH TIME ZONE   null,
   constraint PK_BLOQUEO_LOGIN primary key (persona_id),
   constraint CHK_BLOQUEO_LOGIN_INTENTOS check (intentos_fallidos >= 0)
);

ALTER TABLE bloqueo_login
   ADD CONSTRAINT FK_PERSUSUA_BLOQUEOLOGIN FOREIGN KEY (persona_id)
      REFERENCES pers_usua (persona_id)
      ON DELETE CASCADE ON UPDATE RESTRICT;
