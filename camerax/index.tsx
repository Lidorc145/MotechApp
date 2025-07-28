import { NativeModules } from 'react-native';

const Camera = NativeModules.Camerax
  ? NativeModules.Camerax
  : new Proxy(
      {},
      {
        get() {
          throw new Error("cant get the kt module files");
        },
      }
    );

export function toggleCamera(): Promise<boolean> {
  return Camera.toggleCamera();
}

export function getDummyText(dateString: string): Promise<string> {
  return Camera.getDummyText(dateString);
}
