import { AudioEffectsState, EqualizerState, createDefaultEffectsState } from '../types/auralis';
import { sharedWebAudioDspEngine } from './webAudioDspEngine';

/**
 * Thin wrapper delegating to [sharedWebAudioDspEngine] so both EqualizerStudio and
 * EffectsStudio operate on the exact same real-time Web Audio DSP pipeline.
 */
export class WebAudioEqEngine {
  attachMediaElement(audioEl: HTMLAudioElement): void {
    sharedWebAudioDspEngine.attachMediaElement(audioEl);
  }

  async resumeIfSuspended(): Promise<void> {
    await sharedWebAudioDspEngine.resumeIfSuspended();
  }

  applyState(state: EqualizerState, effects: AudioEffectsState = createDefaultEffectsState()): void {
    sharedWebAudioDspEngine.applyChainState(state, effects);
  }

  get isInitialized(): boolean {
    return sharedWebAudioDspEngine.isInitialized;
  }
}
