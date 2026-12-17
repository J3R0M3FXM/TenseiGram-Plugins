/** Keep the PRIME surfaces embedded in OneGram in light mode. */
export function startAppearance(): () => void {
  const root = document.documentElement;
  root.dataset.primeTheme = "light";
  root.dataset.primePersonalized = "false";
  root.style.colorScheme = "light";
  const meta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
  if (meta) meta.content = "#ffffff";
  return () => {};
}
