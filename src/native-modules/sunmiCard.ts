import { NativeModules } from 'react-native';

const { SunmiCardModule } = NativeModules;

export type CardType = 'MAG' | 'IC' | 'NFC';

export interface MagResult {
    type: 'MAG';
    pan: string;
    track2?: string;
}

export interface ICResult {
    type: 'IC';
    /**
     * PAN obtenido vía EMV (tags 57/5A).
     * Puede venir vacío si el kernel aún no ha cargado los TLVs.
     */
    pan?: string;
    atr?: string;
    cardType?: number;
}

export interface NFCResult {
    type: 'NFC';
    uuid?: string;
    ats?: string;
    cardType?: number;
}

export type CardReadResult = MagResult | ICResult | NFCResult;

/**
 * Inicializa el SDK Sunmi Pay dentro del módulo nativo.
 */
export function initializeSunmi(): Promise<boolean> {
    return SunmiCardModule.initialize();
}

/**
 * Lee una tarjeta de banda magnética y devuelve PAN + track2.
 */
export function readMagCard(): Promise<MagResult> {
    return SunmiCardModule.readMagCard();
}

/**
 * Lee una tarjeta IC (chip). De momento devuelve ATR / tipo.
 * Para PAN EMV completo habrá que extender el módulo nativo.
 */
export function readICCard(): Promise<ICResult> {
    return SunmiCardModule.readICCard();
}

/**
 * Lee una tarjeta NFC (contactless). Devuelve UUID / ATS / tipo.
 */
export function readNFCCard(): Promise<NFCResult> {
    return SunmiCardModule.readNFCCard();
}

/**
 * Cancela cualquier operación de lectura en curso.
 */
export function stopRead(): Promise<boolean> {
    return SunmiCardModule.stopRead();
}