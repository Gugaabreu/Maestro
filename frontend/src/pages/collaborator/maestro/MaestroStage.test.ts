import { expect, it } from 'vitest';
import { axisPosition } from './MaestroStage';

it('põe a fronteira no meio e o marcador sempre do lado em que a pessoa foi classificada', () => {
  // Acima da fronteira é o lado "alto" (Extenso, Ritmado), à esquerda.
  expect(axisPosition(730, 718)).toBeLessThan(50);
  expect(axisPosition(700, 718)).toBeGreaterThan(50);
  // Em cima da fronteira, o pipeline classifica no lado baixo (direita).
  expect(axisPosition(718, 718)).toBeGreaterThan(50);
  // Perto da fronteira fica perto do meio; longe dela, perto da ponta, sem sair da régua.
  expect(Math.abs(axisPosition(730, 718) - 50)).toBeLessThan(Math.abs(axisPosition(1400, 718) - 50));
  expect(axisPosition(100_000, 718)).toBeGreaterThanOrEqual(5);
  expect(axisPosition(0, 718)).toBeLessThanOrEqual(95);
  // A escala é logarítmica: o dobro e a metade ficam à mesma distância do meio (em log1p, aproximadamente).
  expect(Math.abs((50 - axisPosition(1436, 718)) - (axisPosition(359, 718) - 50))).toBeLessThan(1);
});
