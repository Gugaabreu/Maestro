import { act, fireEvent, render } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { FluteMascot } from './FluteMascot';

afterEach(() => vi.useRealTimers());

function mascot() {
  const { container } = render(<FluteMascot />);
  return container.querySelector('.flute-mascot') as HTMLElement;
}

it('toca de olhos fechados, abre ao passar o mouse e fecha ao sair', () => {
  const el = mascot();
  expect(el).toHaveAttribute('data-awake', 'false');
  // Os dois quadros já estão no DOM, então a troca não espera download.
  expect(el.querySelectorAll('img')).toHaveLength(2);
  el.querySelectorAll('img').forEach((img) => expect(img).toHaveAttribute('alt', ''));

  fireEvent.pointerOver(el, { pointerType: 'mouse' });
  expect(el).toHaveAttribute('data-awake', 'true');
  fireEvent.pointerOut(el, { pointerType: 'mouse' });
  expect(el).toHaveAttribute('data-awake', 'false');
});

it('em tela de toque, acorda com um toque e volta a tocar sozinho', () => {
  vi.useFakeTimers();
  const el = mascot();
  fireEvent.pointerDown(el, { pointerType: 'touch' });
  expect(el).toHaveAttribute('data-awake', 'true');
  act(() => { vi.advanceTimersByTime(1999); });
  expect(el).toHaveAttribute('data-awake', 'true');
  act(() => { vi.advanceTimersByTime(1); });
  expect(el).toHaveAttribute('data-awake', 'false');
});
