import {registerRoot, Composition} from 'remotion';
import {Promo, Demo} from './Promo';

const Root = () => (
  <>
    <Composition id="Promo" component={Promo} durationInFrames={750} fps={30} width={1080} height={1920} />
    <Composition id="Demo" component={Demo} durationInFrames={210} fps={30} width={960} height={800} />
  </>
);
registerRoot(Root);
