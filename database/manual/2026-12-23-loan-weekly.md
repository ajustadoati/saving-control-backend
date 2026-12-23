# Cuotas semanales de prestamos

## Alcance

- Solo caja de ahorro original; no aplicar al fork de prestamos.
- P1: capital minimo 2%, interes 0.5% semanal.
- P2: capital minimo 4%, interes 1% semanal.
- Base conjunta por socio/tipo, antes del abono de cada miercoles.
- Inicio: 2026-12-23. No se recalculan ni modifican pagos anteriores.
- Externos y Compartir conservan el funcionamiento anterior.

## Preparacion y despliegue

El control es parte normal del sistema; no depende de un interruptor de piloto
ni del perfil dev. Al crear P1/P2 se fija la tasa y se sincronizan sus pagos
predeterminados. El control de semanas empieza el 2026-12-23.

La unica propiedad de esta politica es `loan.weekly.start-date`, con valor
predeterminado `2026-12-23`. Debe ser miercoles. Si se cambia antes del primer
uso, ajustar tambien el corte de fecha del script de configuraciones; no cambiar
la fecha una vez que existan cobros con control semanal.

Orden obligatorio, con una ventana sin escrituras de pagos/prestamos:

1. Validar copia de seguridad y conservar las versiones desplegadas.
2. Revisar si existen pagos P1/P2 desde 2026-12-23 sin control semanal: si los hay,
   conciliarlos primero; la aplicacion los bloquea para evitar un segundo cobro.
3. Ejecutar UNA VEZ `2026-12-23-loan-weekly.sql` antes del backend nuevo.
   Crea tres tablas y una columna opcional en `loan_payment`, sin reescribir
   pagos, saldos ni distribuciones existentes.
4. Ejecutar como SCRIPT completo `2026-12-23-loan-weekly-defaults.sql` en una
   sola conexion, con cliente UTF-8. Actualiza importes existentes conservando
   sus IDs; inserta solo conceptos faltantes con importe positivo. Se puede
   repetir de forma serial. Los duplicados previos se conservan y actualizan,
   pero la pantalla de Pagos los sustituye por una sola linea por concepto.
5. Desplegar backend antes de frontend. Verificar permisos, consulta de cuotas,
   configuraciones y reporte antes de reabrir el registro de pagos.

No usar los perfiles/datasources locales en produccion ni subir environments.ts
con una URL local. El despliegue productivo requiere autorizacion independiente.
Despues de cobrar con el nuevo control, no revertir solo el binario: conservar y
conciliar los registros de capital, credito y efectivo antes de una recuperacion.

## Cobro y credito

- La pantalla calcula las cuotas usando la fecha seleccionada del pago.
- Los prestamos existentes participan automaticamente desde la fecha inicial;
  la pantalla calcula sus cuotas aunque no tengan configuracion previa.
- Para que los prestamos existentes tambien figuren en Gestion de Socio,
  ejecutar `2026-12-23-loan-weekly-defaults.sql` despues del esquema y del
  respaldo. Actualiza capital e interes P1/P2 existentes y crea los faltantes,
  sin duplicar al repetirlo. Los conceptos P1/P2 sin deuda quedan en cero,
  conservando sus IDs. No toca ahorro, administrativo, suministros ni externos.
  Usa el corte 2026-12-23.
- Al crear un prestamo nuevo se crean o actualizan los pagos predeterminados de
  capital e interes de su tipo, sin crear otra configuracion equivalente.
- El capital minimo se calcula en centavos (HALF_UP), limitado al saldo real.
- Solo el interes a cobrar se redondea al dolar superior, despues de aplicar el
  credito disponible. El calculo interno conserva seis decimales.
- Ejemplo: base P1 1,230.00, interes 6.15, cobro 7.00, credito 0.85.
  Tras abonar capital 24.60, la siguiente base es 1,205.40: interes 6.027,
  menos credito 0.85, cobro 6.00 y nuevo credito 0.823.
- El credito es de intereses del mismo socio/tipo, no reduce capital y no es
  efectivo nuevo cuando se utiliza.
- Las semanas pendientes se cubren de la mas antigua a la mas reciente.
- El capital pagado se aplica FIFO entre prestamos del mismo tipo.
- Se permite omitir una linea y pagar intereses parcialmente. Si se incluye
  capital, debe alcanzar el minimo pendiente; nunca puede superar el saldo.
- Un abono extra reduce deuda, no paga cuotas de capital futuras por adelantado.

## Corte semanal

La primera operacion semanal guarda el saldo base de esa jornada. Un prestamo
otorgado despues de ese corte participa desde el siguiente miercoles. Las
semanas sin cobro se proyectan al consultar y se fijan al registrar una operacion.
La consulta GET no crea movimientos ni cuotas persistidas.

## Reportes y reversiones

- Los cobros reales conservan los enums ABONO_INTERES e INTERESES_2.
- No se modifica el algoritmo de distribucion ni sus registros existentes.
- El efectivo entra una sola vez; consumir credito no genera otro ingreso.
- La reversion restaura capital, efectivo y credito. Si existen cobros
  posteriores dependientes del credito, deben revertirse primero.
- Desde el inicio del control los abonos P1/P2 deben pasar por multipagos;
  el endpoint directo de pagos a prestamos rechaza esas operaciones.
- Si existen pagos posteriores al inicio sin referencia al control semanal,
  se bloquea el cobro para conciliarlos, en lugar de cobrarlos nuevamente.

## Verificacion realizada

- 64 pruebas backend y 12 pruebas de helpers frontend.
- Compilacion de plantillas Angular.
- Integracion HTTP/MySQL con datos sinteticos y base desechable: altas,
  configuraciones sin duplicar, P1/P2, minimos, FIFO, credito, efectivo unico,
  reporte, reversion exacta y rollback completo ante error.
- Base local respaldada antes de aplicar el esquema. No se hicieron pagos de
  prueba sobre socios reales de la copia local.
- Interfaz local comprobada con fecha 2026-12-23 y prestamos existentes.
