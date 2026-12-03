# Brechas de backend — spec 013-budgets

Revisado el 2026-12-03 **leyendo el código** de `familyFinAI-backend` (`main`,
`6ea0531`). Nada se ha probado en ejecución.

| ID | Brecha | Estado | Evidencia |
| --- | --- | --- | --- |
| BG-01 | Lo gastado se acumula con eventos: los gastos anteriores a la creación del presupuesto no se cuentan y cambiar solo la fecha de un movimiento no traslada el gasto de mes. | No afecta: la app calcula lo gastado (2026-12-03) | `on-item-recorded.event-handler.ts`; `FinancialItem.updateOccurredOn` no emite evento; `casos-de-uso-budgeting.md`, «Backfill histórico» |
| BG-02 | Eliminar, reclasificar o rebajar un gasto que no estaba acumulado puede dejar el gastado por debajo de cero: se lanza `InvalidMoneyError` **después** de guardar o borrar el movimiento, así que la app recibiría un error por un cambio ya hecho. Afecta a Movimientos (007) aunque la app no use el acumulado. | Abierta | `BudgetPeriodStatus.removeSpending`; `delete-financial-item.usecase.ts`; `InProcessEventBus.publish` espera a los manejadores |
| BG-03 | No se puede volver a crear el presupuesto de una categoría tras desactivarlo: el índice único es por familia y categoría, y el alta solo comprueba los activos. | Sustituida por BG-07 (presupuestos por mes, 2026-12-03) | Migración `0005`; `create-budget-configuration.usecase.ts`; `drizzle-budget-configuration.repository.ts` |
| BG-04 | `GET /families/:id/budgets` solo devuelve el límite resuelto: no dice el monto mensual ni si el mes tiene monto especial. | Sustituida por BG-07 (presupuestos por mes, 2026-12-03) | `get-budgets.query.ts`; `serializeBudget` |
| BG-05 | Sin historia: cualquier mes lista los presupuestos activos hoy con su monto actual, y los desactivados desaparecen también de los meses pasados. | Sustituida por BG-07 (presupuestos por mes, 2026-12-03) | `get-budgets.query.ts` |
| BG-06 | Eliminar una categoría sin movimientos no mira sus presupuestos: queda uno activo que no se lista, no se puede quitar desde la app y bloquea el cambio de moneda. | Abierta | `category-deletion.service.ts`; `get-budgets.query.ts`; `existsActiveByFamilyId` |
| BG-07 | El modelo es un monto recurrente con excepciones; la app necesita presupuestos independientes por mes. | Abierta | `budget-configuration.ts`; `get-budgets.query.ts` |
| BG-08 | No existe copiar los presupuestos de un mes a otro. | Abierta | `budgeting.routes.ts` |
| BG-09 | El cambio de moneda se bloquea con cualquier configuración activa; falta definirlo para presupuestos por mes. | Abierta | `family-financial-activity.adapter.ts` |

## Qué se pide al backend antes del PLAN

Decidido el 2026-12-03: se cambia el modelo en lugar de simularlo con un monto base
de 0. Las rutas y nombres los fija el backend.

- **BG-07:** un presupuesto es familia + categoría de gasto + mes + monto, como
  máximo uno por categoría y mes. Listar un mes devuelve solo los de ese mes (con su
  identificador, categoría y límite); crear, cambiar y quitar afectan a un solo mes;
  tras quitarlo se puede volver a crear. Cualquier miembro puede hacerlo. Incluye
  decidir qué pasa con las configuraciones ya guardadas.
- **BG-08:** copiar a un mes sin presupuestos los del mes anterior, de forma
  completa o nada, sin sobrescribir ni duplicar al repetir, e informando de las
  categorías archivadas omitidas.
- **BG-02:** registrar, editar, reclasificar y eliminar movimientos no falla nunca
  por el estado de los presupuestos. La app no usa el acumulado de gasto del backend.
- **BG-06:** al eliminar una categoría, sus presupuestos se eliminan y no bloquean
  la moneda; incluye corregir los huérfanos que ya existan.
- **BG-09:** solo los presupuestos del mes en curso y futuros bloquean el cambio de
  moneda.
