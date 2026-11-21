import { act, fireEvent, render } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { InstrumentMascot } from './InstrumentMascot';
import type { InstrumentId } from './instruments';

afterEach(() => vi.useRealTimers());

function mascot(id: InstrumentId = 'BL') {
  const { container } = render(<InstrumentMascot id={id} />);
  return container.querySelector('.stage-mascot') as HTMLElement;
}

it.each([
  ['BL', 'flauta'], ['EL', 'harpa'], ['BR', 'violino'], ['ER', 'violoncelo'],
] as const)('%s usa os dois quadros de %s, decorativos e com espaço reservado', (id, file) => {
  const el = mascot(id);
  const [closed, open] = el.querySelectorAll('img');
  expect(closed).toHaveAttribute('src', `/maestro/${file}-fechado.webp`);
  expect(open).toHaveAttribute('src', `/maestro/${file}-aberto.webp`);
  // Decorativo: o perfil já está no título, então os leitores de tela ignoram as imagens.
  [closed, open].forEach((img) => expect(img).toHaveAttribute('alt', ''));
  expect(el.style.aspectRatio).not.toBe('');
});

it('toca de olhos fechados, abre ao passar o mouse e fecha ao sair', () => {
  const el = mascot();
  expect(el).toHaveAttribute('data-awake', 'false');
  fireEvent.pointerOver(el, { pointerType: 'mouse' });
  expect(el).toHaveAttribute('data-awake', 'true');
  fireEvent.pointerOut(el, { pointerType: 'mouse' });
  expect(el).toHaveAttribute('data-awake', 'false');
});

it('em tela de toque, acorda com um toque e volta a tocar sozinho', () => {
  vi.useFakeTimers();
  const el = mascot('ER');
  fireEvent.pointerDown(el, { pointerType: 'touch' });
  expect(el).toHaveAttribute('data-awake', 'true');
  act(() => { vi.advanceTimersByTime(1999); });
  expect(el).toHaveAttribute('data-awake', 'true');
  act(() => { vi.advanceTimersByTime(1); });
  expect(el).toHaveAttribute('data-awake', 'false');
});
