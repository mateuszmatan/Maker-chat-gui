import {DOCUMENT, Inject, Injectable} from '@angular/core';
@Injectable({
    providedIn: 'root',
})
export class HeaderFooterService {
    private DEFAULT_DOMAIN: string = 'https://apps.bbh.com';
    private DEV_ENVIRONMENT: string = 'https://maker-chat-sy-endt-makerchatint-r.apps.ocp4q.bbh.com/';
    private INFUSE_DOMAINS = new Map<string, string>([
        ['r', 'https://rdapps.bbh.com'],
        ['rd', 'https://rdapps.bbh.com'],
        ['qc', 'https://qcapps.bbh.com'],
        ['q', 'https://qcapps.bbh.com'],
        ['ce', 'https://ceapps.bbh.com'],
    ]);

    constructor(@Inject(DOCUMENT) private document: Document) {
    }

    public loadHeader(): Promise<void> {
        return this.correctScriptDomain('common-header/dce-common-header.js', this.document)
    }

    public loadFooter(): Promise<void> {
        return this.correctScriptDomain('common-footer/dce-common-footer.js', this.document)
    }

    private getDomainByEnv(appsDomain: string | undefined): string {
        return appsDomain ?? this.DEFAULT_DOMAIN;
    }

    private isInternalContainerDomain(domain: string) {
        return domain.match(/nav-anomaly\.(\w{2}).apps/);
    }

    private isDevEnvironment(domain: string): boolean {
        return this.DEV_ENVIRONMENT === domain;
    }

    private getEnvByRegex() {
        const domain: string = document.location.host;
        const containerDomains: string[] = ['containerapps', 'rdcontainerapps', 'qccontainerapps', 'cecontainerapps'];
        if (containerDomains.some((el) => domain.includes(el))) {
            const env = domain.match(/\.(\w{2})containerapps/);
            return env != null ? env[1] : '';
        } else if (this.isDevEnvironment(domain)) {
            return 'rd';
        } else if (this.isInternalContainerDomain(domain) !== undefined) {
            return this.isInternalContainerDomain(domain);
        } else {
            return domain.match(/nav-anomaly-([rqcba])[^-]*/);
        }
    }

    private correctScriptDomain(path: string, doc: Document): Promise<void> {
        return new Promise<void>((resolve, reject) => {
            let node = doc.createElement('script');
            node.type = 'text/javascript';
            node.async = true;
            node.src = this.getDomainByEnv(this.INFUSE_DOMAINS.get(<string>this.getEnvByRegex())) + '/dceclienthub/' + path;
            node.onload = () => resolve();
            node.onerror = () => reject();
            doc.getElementsByTagName('head')[0].appendChild(node);
        });
    }
}