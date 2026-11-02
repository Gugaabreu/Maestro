import test from 'node:test';
import assert from 'node:assert/strict';
import { createDashboardClock, dashboardPeriodRanges } from '../src/domain/dashboardPeriod.js';

test('congela a janela de homologação na data ISO configurada', () => {
  const now = createDashboardClock('2026-08-01');
  assert.deepEqual(dashboardPeriodRanges('MONTHLY', now()), {
    current: { inicio: '2026-07-01T00:00:00', fim: '2026-08-01T00:00:00' },
    previous: { inicio: '2026-06-01T00:00:00', fim: '2026-07-01T00:00:00' },
  });
  assert.notStrictEqual(now(), now(), 'cada leitura deve devolver uma cópia da data fixa');
});

test('rejeita data de referência inválida antes de atender requisições', () => {
  assert.throws(() => createDashboardClock('01/10/2026'), /YYYY-MM-DD/);
  assert.throws(() => createDashboardClock('2026-02-30'), /data inválida/);
});

test('seleciona julho de 2026 e recusa meses ainda não encerrados', () => {
  const now = new Date('2026-11-02T12:00:00.000Z');
  assert.deepEqual(dashboardPeriodRanges('MONTHLY', now, '2026-07'), {
    current: { inicio: '2026-07-01T00:00:00', fim: '2026-08-01T00:00:00' },
    previous: { inicio: '2026-06-01T00:00:00', fim: '2026-07-01T00:00:00' },
  });
  assert.throws(() => dashboardPeriodRanges('MONTHLY', now, '2026-11'), /mês completo/);
  assert.throws(() => dashboardPeriodRanges('MONTHLY', now, '2026-13'), /mês completo/);
});
