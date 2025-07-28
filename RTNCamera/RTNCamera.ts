import type { ViewProps } from 'react-native';
import { codegenNativeComponent } from 'react-native';

// The interface is now empty except for the default ViewProps
export interface NativeProps extends ViewProps {}

export default codegenNativeComponent<NativeProps>('RTNCamera');
