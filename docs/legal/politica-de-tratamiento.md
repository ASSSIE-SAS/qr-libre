# Política de Tratamiento de Datos Personales — QR Libre

**Versión del documento:** 1.0
**Vigente desde:** la publicación de esta versión

## 1. Responsable del tratamiento

- **Razón social:** ASSSIE SAS
- **NIT:** 901.007.152-1
- **Domicilio:** KR 90C # 6A 67, Casa 199, Bogotá
- **Correo electrónico:** hola@asssie.co
- **Teléfono:** 300 520 4177
- **Persona responsable de atender consultas y reclamos:** ASSSIE SAS

Esta política se expide en cumplimiento de la Ley 1581 de 2012 y del Decreto 1377 de 2013, y aplica a los datos personales tratados por ASSSIE SAS en la aplicación QR Libre y en los servicios que la respaldan.

## 2. Alcance y definiciones

Se aplican las definiciones de la Ley 1581 de 2012: **dato personal**, **tratamiento**, **titular**, **responsable** y **encargado**. En esta política:

- **El comercio** es el titular de sus propios datos (por ejemplo, su correo electrónico) y el responsable de los avisos que decide reenviar.
- **ASSSIE SAS** es responsable del tratamiento de los datos del comercio y encargado de los datos de terceros que aparecen en los avisos del banco que el comercio reenvía.
- **El pagador** es el tercero cuyos datos (nombre, monto, referencia) aparecen en el aviso del banco.

## 3. Principios

ASSSIE SAS aplica los principios de legalidad, finalidad, libertad, veracidad, transparencia, acceso y circulación restringida, seguridad y confidencialidad (artículo 4 de la Ley 1581 de 2012). En particular: solo trata los datos necesarios para la finalidad informada y los suprime cuando deja de ser necesaria.

## 4. Datos que tratamos y finalidades

| Contexto | Datos | Finalidad | ¿Sale del teléfono? |
|---|---|---|---|
| Uso local de la app | Título y texto de las notificaciones de las apps que el comercio elige; historial de pagos | Mostrar el monto, avisar y guardar el historial en el teléfono | No |
| Cuenta personal (opcional) | Correo personal, nombre, foto de perfil (opcional), preferencias (tema, horas del turno y ocultar saldo) y token de sesión revocable (cifrado en el teléfono) | Crear la cuenta, iniciar sesión sin contraseña con un código de 6 dígitos, editar el nombre, mostrar el mismo perfil y las mismas preferencias en los teléfonos donde entra el titular y vincular el correo de validación | Sí, al backend de ASSSIE SAS; la foto se envía reducida y sin datos de ubicación |
| Validación por correo (opcional) | Correo de validación del comercio (puede ser distinto del correo personal de la cuenta), token de dispositivo revocable, observaciones de pago | Enviar un código, vincular el dispositivo y leer las observaciones del comercio | Sí, al backend de ASSSIE SAS |
| Validación de comprobantes (opcional) | Contenido del QR del comprobante Nequi; si el pago es nuevo, monto, fecha y referencia | Consultar la API de Nequi para validar el pago y registrar observaciones nuevas | Sí, al backend de ASSSIE SAS, que consulta la API de Nequi |
| Aviso push (solo con el teléfono vinculado) | Identificador que Google (Firebase) le asigna a la app en ese teléfono y datos técnicos de la conexión | Despertar la app cuando llega un pago, aunque esté cerrada | Sí, a Google y al backend de ASSSIE SAS |
| Ingesta de avisos reenviados | Remitente, asunto, cuerpo del aviso y datos del pago (nombre del pagador o del destinatario, últimos 4 dígitos de la cuenta, monto, fecha y referencia) | Extraer el banco, el monto, la fecha, la referencia, los últimos 4 dígitos de la cuenta y, en los pagos que hace el comercio, el destinatario | Sí, al backend de ASSSIE SAS |
| Diagnóstico de fallos | Dominio del remitente, hash del asunto y motivo | Detectar correos que no se pueden leer, sin guardar el contenido | Sí, al backend de ASSSIE SAS |
| Diagnóstico de la app (solo con el teléfono vinculado) | Tipo de excepción y traza del último fallo, versión y modelo del teléfono; acceso a notificaciones, permiso de notificaciones, ahorro de batería y estado del parlante | Avisar de fallos y de ajustes del teléfono que impiden anunciar pagos, sin incluir el texto de las notificaciones | Sí, al backend de ASSSIE SAS |

El texto completo de las notificaciones **no** se envía a ningún servidor. La cuenta personal opcional, la validación por correo con su aviso push, la validación de comprobantes, el diagnóstico con el teléfono vinculado, y el aviso y la descarga de versiones nuevas son lo único que usa internet, y todos son opcionales. La descarga de una versión nueva solo se hace cuando el titular lo solicita, desde `https://api.asssie.co`, y Android pide confirmación antes de instalar. El aviso push llega vacío: no lleva el monto, el banco ni el nombre del comercio. Mientras el teléfono no esté vinculado, la app no pide ningún identificador a Google. Al validar un comprobante, el contenido del QR crudo y el nombre del pagador no se almacenan. La foto de perfil y las preferencias solo se envían si el titular entra con su cuenta, y solo las recibe quien entra con esa misma cuenta. El parlante emparejado y la clave Bre-B no se envían. Con el teléfono vinculado, la app envía una vez el último fallo (tipo de excepción y traza, sin el mensaje) y el estado del teléfono para diagnosticar por qué no suenan los avisos; al desvincularlo deja de enviarlos.

## 5. Autorización

El tratamiento requiere autorización previa, expresa e informada del titular, salvo las excepciones legales (artículos 9 y 10 de la Ley 1581 de 2012). ASSSIE SAS solicita la autorización al momento de la recolección, informa la finalidad y conserva prueba de ella (Decreto 1377 de 2013, artículos 5, 7 y 8). La app registra la fecha y la versión del texto aceptado. El silencio no se entiende como autorización.

Cuando no hay cuenta personal y la validación por correo y la validación de comprobantes están desactivadas, la app funciona sin enviar datos a ASSSIE SAS.

## 6. Derechos del titular

El titular puede (artículo 8 de la Ley 1581 de 2012):

1. Conocer, actualizar y rectificar sus datos.
2. Solicitar prueba de la autorización otorgada.
3. Ser informado sobre el uso dado a sus datos.
4. Presentar queja ante la Superintendencia de Industria y Comercio (SIC).
5. Revocar la autorización y/o solicitar la supresión del dato.
6. Acceder gratuitamente a sus datos.

## 7. Consultas y reclamos

- **Canal:** hola@asssie.co, asunto «Consulta» o «Reclamo de datos personales».
- **Responsable:** ASSSIE SAS, teléfono 300 520 4177.
- **Consultas:** se atienden en un máximo de **10 días hábiles**, prorrogables por 5 días hábiles más, informando el motivo (artículo 14 de la Ley 1581 de 2012).
- **Reclamos:** se atienden en un máximo de **15 días hábiles**, prorrogables por 8 días hábiles más (artículo 15 de la Ley 1581 de 2012). El reclamo debe identificar al titular, describir los hechos y adjuntar los documentos que se quieran hacer valer.
- Agotado el trámite de consulta o reclamo, el titular puede acudir a la SIC (artículo 16 de la Ley 1581 de 2012).

## 8. Seguridad y confidencialidad

ASSSIE SAS adopta medidas técnicas y administrativas para evitar el acceso, uso o divulgación no autorizados (artículo 4, literales g y h, y artículo 17 de la Ley 1581 de 2012). Entre otras: los tokens de administración se guardan solo como hash; los tokens de cuenta y de dispositivo son revocables y se guardan hasheados en el servidor; en el teléfono, el token de sesión de cuenta y el token de dispositivo se cifran con el Keystore de Android; la foto de perfil y las preferencias solo se entregan a la sesión de la propia cuenta; el correo personal de la cuenta y el correo de validación del comercio sí se almacenan como datos de la cuenta y del comercio; el texto completo de los correos reenviados solo se procesa para extraer los datos del pago (sección 4) y se descarta al terminar la petición.

## 9. Subencargados y transmisión internacional

Para prestar el servicio, ASSSIE SAS se apoya en:

- **Cloudflare, Inc.** (enrutamiento de correo y túneles), Estados Unidos.
- **Resend** (envío de correos), Estados Unidos.
- **Google LLC** (Firebase Cloud Messaging, aviso push), Estados Unidos.
- **Nequi** (API de Nequi, consulta para validar comprobantes de pago), Colombia.
- **GitHub, Inc.** (seguimiento de fallos de la app: tipo de excepción, traza, versión y modelo del teléfono), Estados Unidos. Un reporte puede abrirse como incidencia en el repositorio público de QR Libre, sin el correo ni datos de la cuenta.
- Hosting propio operado por ASSSIE SAS.

Estos proveedores tratan datos por cuenta de ASSSIE SAS. Para la validación de comprobantes, ASSSIE SAS consulta la API de Nequi desde el backend; el QR crudo y el nombre del pagador no se almacenan. La transmisión internacional se ampara en un contrato con el encargado conforme al artículo 25 del Decreto 1377 de 2013, y en las reglas del artículo 26 de la Ley 1581 de 2012. La lista de subencargados se actualizará si cambia.

## 10. Datos de terceros (el pagador y el destinatario)

El aviso que el comercio reenvía puede contener datos del pagador o de quien recibe un pago del comercio. El comercio declara que cuenta con una base legal para reenviarlo. ASSSIE SAS trata esos datos **solo** para registrar el pago: el nombre del pagador que viene en el aviso no se almacena; el nombre o la llave del destinatario de un pago que hace el comercio sí, durante el plazo de la sección 11. No los usa para fines propios y no los cede a terceros distintos de los subencargados necesarios para operar el servicio. En la validación de comprobantes, el nombre del pagador que aparezca en el comprobante no se almacena.

## 11. Retención y supresión


- **Correo completo:** no se almacena; se procesa y se descarta al terminar la petición.
- **Observaciones de pago** (monto, banco, referencia, fecha, estado, últimos 4 dígitos de la cuenta y, en los pagos que hace el comercio, nombre o llave del destinatario): **90 días** desde su registro.
- **Comprobante de Nequi:** el QR crudo y el nombre del pagador no se almacenan; si el pago es nuevo, se guarda como observación (monto, fecha y referencia) durante **90 días**.
- **Cuenta personal** (correo personal, nombre, foto, preferencias y sesión): mientras la cuenta esté activa. Cerrar sesión revoca la sesión en el servidor; desde Mi cuenta → Eliminar cuenta, o por los canales de derechos (sección 7), se elimina la cuenta; el comercio vinculado se revoca en ese momento y sus datos se eliminan en un máximo de **30 días**.
- **Correo de validación del comercio y token de dispositivo:** mientras la validación esté activa; al revocar, se eliminan en un máximo de **30 días**.
- **Foto de perfil y preferencias:** mientras la cuenta esté activa; una foto nueva reemplaza a la anterior, y al eliminar la cuenta se borran del servidor en ese momento.
- **Identificador del aviso push:** mientras el teléfono esté vinculado; al desvincularlo, la app pide eliminarlo.
- **Registros de fallo** (dominio, hash del asunto, motivo): **90 días**, sin contenido.
- **Reportes de fallo de la app** (tipo de excepción, traza, versión y modelo): **90 días**, sin el mensaje de la notificación. Si el reporte se abrió como incidencia en GitHub, esa copia no se borra con este plazo.
- **Estado del teléfono** (accesos, permiso, ahorro de batería y parlante): solo en los registros operativos del servicio, sin almacenarse en la base de datos.
- **Historial local:** permanece en el teléfono hasta que el comercio use «Vaciar historial» o desinstale la app.

Cumplido el plazo, los datos se suprimen, salvo obligación legal o contractual de conservarlos (artículo 11 del Decreto 1377 de 2013).

## 12. Registro Nacional de Bases de Datos

ASSSIE SAS evaluará e inscribirá en el Registro Nacional de Bases de Datos (RNBD) de la SIC las bases que correspondan, conforme al artículo 25 de la Ley 1581 de 2012 y al Decreto 886 de 2014.

## 13. Vigencia y cambios

Esta política rige desde su publicación. El período de vigencia de las bases corresponde a los plazos de la sección 11. Los cambios sustanciales se comunicarán antes de implementarse; si cambia la finalidad, se pedirá una nueva autorización (Decreto 1377 de 2013, artículo 5).

## 14. Contacto

ASSSIE SAS — KR 90C # 6A 67, Casa 199, Bogotá — hola@asssie.co — 300 520 4177.
