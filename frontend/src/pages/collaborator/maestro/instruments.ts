/**
 * Catálogo de apresentação dos quatro perfis por eixos.
 *
 * Os perfis vêm de dois eixos medidos (sui376-eixos-2.0.0):
 * - tamanho do pedido: E (extenso) ou B (breve), por tokens por chamada;
 * - frequência: R (ritmado, uso em mais dias) ou L (livre, uso em menos dias).
 * Os instrumentos são só nomes de apresentação: nenhum vale mais que outro.
 */
export type InstrumentId = 'ER' | 'EL' | 'BR' | 'BL';

export interface Instrument {
  id: InstrumentId;
  name: string;
  length: 'E' | 'B';
  rhythm: 'R' | 'L';
  tags: string[];
  timbre: string;
}

export const instruments: Record<InstrumentId, Instrument> = {
  ER: {
    id: 'ER', name: 'Violoncelo', length: 'E', rhythm: 'R',
    tags: ['#Profundidade', '#Constância'],
    timbre: 'Uma voz grave e contínua: você conversa com profundidade, em pedidos detalhados, quase todo dia.',
  },
  EL: {
    id: 'EL', name: 'Harpa', length: 'E', rhythm: 'L',
    tags: ['#NarrativaLonga', '#EmOndas'],
    timbre: 'Você tece pedidos longos e aparece em ondas: quando a música pede, ela vem inteira.',
  },
  BR: {
    id: 'BR', name: 'Violino', length: 'B', rhythm: 'R',
    tags: ['#DiretoAoPonto', '#CompassoDiário'],
    timbre: 'Arcadas curtas e precisas, num compasso que se repete quase todo dia.',
  },
  BL: {
    id: 'BL', name: 'Flauta', length: 'B', rhythm: 'L',
    tags: ['#SoproCurto', '#Improviso'],
    timbre: 'Leve e ágil: pedidos curtos, com uso quando a melodia aparece.',
  },
};

export const instrumentOrder: InstrumentId[] = ['ER', 'EL', 'BR', 'BL'];

export function instrumentFor(profileId: string | null | undefined): Instrument | null {
  return profileId && profileId in instruments ? instruments[profileId as InstrumentId] : null;
}

/** Duetos dividem um eixo com o perfil; o contraste não divide nenhum. */
export function neighbours(instrument: Instrument) {
  const others = instrumentOrder.map((id) => instruments[id]).filter((other) => other.id !== instrument.id);
  return {
    duets: others.filter((other) => other.length === instrument.length || other.rhythm === instrument.rhythm),
    contrasts: others.filter((other) => other.length !== instrument.length && other.rhythm !== instrument.rhythm),
  };
}

export const axisLabels = {
  length: { E: 'Extenso', B: 'Breve' },
  rhythm: { R: 'Ritmado', L: 'Livre' },
} as const;
