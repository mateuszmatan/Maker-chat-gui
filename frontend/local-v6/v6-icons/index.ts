import {SvgIconRegistryService} from 'angular-svg-icon';

const strokeIcon = (paths: string): string =>
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${paths}</svg>`;

const LOCAL_ICONS: Record<string, string> = {
    'v6-menu': strokeIcon('<path d="M4 6h16M4 12h16M4 18h16"/>'),
    'v6-chevron-right': strokeIcon('<path d="M9 6l6 6-6 6"/>'),
};

export function v6RegisterIcons(registry: SvgIconRegistryService): void {
    Object.entries(LOCAL_ICONS).forEach(([name, svg]) => registry.addSvg(name, svg));
}
