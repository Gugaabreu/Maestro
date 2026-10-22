import { useCallback, useEffect, useState } from 'react';
import type { DashboardFilterOptions } from '../services/dashboards';

export type DashboardFilterOptionsLoader = (signal?: AbortSignal) => Promise<DashboardFilterOptions>;

export function useDashboardFilterOptions(load: DashboardFilterOptionsLoader) {
  const [options, setOptions] = useState<DashboardFilterOptions>({ tools: [] });
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);
  const [reload, setReload] = useState(0);

  const retry = useCallback(() => setReload((value) => value + 1), []);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    load(controller.signal).then((result) => {
      if (!controller.signal.aborted) setOptions(result);
    }).catch((caught: unknown) => {
      if (!controller.signal.aborted) {
        setOptions({ tools: [] });
        setError(caught);
      }
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, [load, reload]);

  return { options, error, loading, retry };
}
