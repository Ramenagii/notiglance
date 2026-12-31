import React from 'react';
import {AbsoluteFill, Audio, interpolate, spring, staticFile, useCurrentFrame, useVideoConfig} from 'remotion';
import {loadFont} from '@remotion/google-fonts/Roboto';

const {fontFamily} = loadFont('normal', {weights: ['400', '500', '700'], subsets: ['latin', 'latin-ext']});
const BLUE = '#0069D9';
const GREY = '#55555B';
const clamp = {extrapolateLeft: 'clamp', extrapolateRight: 'clamp'};
const fade = (f, a, b) => interpolate(f, [a, b], [0, 1], clamp);
// Visible between start and end, with short fades
const window_ = (f, start, end) => Math.min(fade(f, start, start + 8), 1 - fade(f, end - 8, end));

// Sample notifications only
const NOTIFS = [
  ['Messenger', 'Josh', 'Nasa BGC na kami, tara!'],
  ['GCash', 'Money Received', 'You have received ₱2,500.00 from Josh Reyes.'],
  ['Shopee', 'Parcel Out for Delivery', 'Your parcel is nearby. Rider will arrive shortly.'],
  ['Slack', '#product-eng', 'Meeting moved to 3 PM today'],
  ['Messenger', 'Anna', 'Are you coming later?'],
  ['Grab', 'GrabFood', 'Driver picked up your order and is on the way'],
  ['GCash', 'Flash Deal!', 'Claim your exclusive voucher and win cashback today'],
  ['Teams', 'Design Review', 'Maya shared updated widget mocks'],
  ['Gmail', 'Meralco e-Bill', 'Your monthly statement and bill due receipt is ready'],
  ['Shopee', 'Parcel update', 'Your parcel is in transit at Manila hub'],
];

const ROWS = [
  ['People', 'Josh, Anna · "Nasa BGC na kami, tara!"', 18],
  ['Work', 'Slack · Meeting moved to 3 PM', 16],
  ['Money', 'GCash · +₱2,500 from Josh', 4],
  ['Deliveries', 'Shopee · Arriving nearby', 9],
];

const Background = () => (
  <AbsoluteFill style={{background: 'linear-gradient(160deg, #12485C 0%, #1F6F8B 45%, #4FA3A5 100%)'}} />
);

const Notif = ({data: [app, title, text], style}) => (
  <div style={{position: 'absolute', width: 900, height: 150, boxSizing: 'border-box', padding: '20px 32px', borderRadius: 36, background: '#FFFFFF', boxShadow: '0 6px 20px rgba(0,0,0,.18)', ...style}}>
    <div style={{fontSize: 24, color: GREY}}>{app}</div>
    <div style={{fontSize: 32, fontWeight: 700}}>{title}</div>
    <div style={{fontSize: 28, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis'}}>{text}</div>
  </div>
);

const Widget = ({caughtUp, press = 1, style}) => (
  <div style={{width: 900, boxSizing: 'border-box', padding: '36px 40px 40px', borderRadius: 60, background: 'rgba(247,247,250,.94)', border: '2px solid rgba(255,255,255,.7)', ...style}}>
    <div style={{display: 'flex', alignItems: 'center', height: 88, marginBottom: 14}}>
      <div style={{fontSize: 54, fontWeight: 700, letterSpacing: -1}}>{caughtUp ? 'Caught up' : '47 new'}</div>
      <div style={{flex: 1, fontSize: 32, color: GREY, marginLeft: 20}}>{caughtUp ? '47 saved' : 'since 9:15 AM'}</div>
      {!caughtUp && (
        <div style={{background: BLUE, color: '#FFF', borderRadius: 50, padding: '20px 36px', fontSize: 34, fontWeight: 500, transform: `scale(${press})`}}>
          Caught up
        </div>
      )}
    </div>
    {ROWS.map(([name, line, n]) => (
      <div key={name} style={{display: 'flex', marginTop: 20}}>
        <div style={{width: 20, height: 20, borderRadius: 10, marginTop: 14, marginRight: 20, background: caughtUp ? 'transparent' : BLUE}} />
        <div style={{flex: 1}}>
          <div style={{fontSize: 38, lineHeight: '48px', fontWeight: caughtUp ? 500 : 700}}>{name}</div>
          <div style={{fontSize: 34, lineHeight: '44px', color: GREY}}>{line}</div>
        </div>
        <div style={{fontSize: 32, lineHeight: '48px', color: GREY}}>{caughtUp ? n : `${n} new`}</div>
      </div>
    ))}
  </div>
);

const Finger = ({frame, at, x, y}) => (
  <div style={{position: 'absolute', left: x - 45, top: y - 45, width: 90, height: 90, borderRadius: 45, background: 'rgba(0,0,0,.28)', border: '4px solid rgba(255,255,255,.9)', boxSizing: 'border-box', opacity: window_(frame, at - 22, at + 20), transform: `scale(${interpolate(frame, [at - 14, at, at + 8], [1.35, 0.85, 1.1], clamp)})`}} />
);
const pressAt = (f, at) => interpolate(f, [at - 6, at, at + 4], [1, 0.94, 1], clamp);

// Words pop in one after another; "|" starts a new line
const Words = ({frame, start, text, gap = 4}) => {
  let n = 0;
  return text.split('|').map((line, i) => (
    <div key={i}>
      {line.split(' ').map((word, j) => {
        const p = interpolate(frame, [start + n * gap, start + n++ * gap + 7], [0, 1], clamp);
        return (
          <span key={j} style={{display: 'inline-block', margin: '0 .13em', opacity: p, transform: `translateY(${(1 - p) * 24}px) scale(${0.9 + p * 0.1})`}}>
            {word}
          </span>
        );
      })}
    </div>
  ));
};

const Caption = ({frame, start, end, text}) => (
  <div style={{position: 'absolute', top: 230, left: 50, right: 50, textAlign: 'center', color: '#FFF', fontSize: 88, lineHeight: '100px', fontWeight: 700, letterSpacing: -2, opacity: 1 - fade(frame, end - 8, end)}}>
    <Words frame={frame} start={start} text={text} />
  </div>
);

// Explains the scene. Kept above the area TikTok and Reels cover with buttons.
const Subtitle = ({frame, start, end, text}) => (
  <div style={{position: 'absolute', top: 1390, left: 90, right: 90, display: 'flex', justifyContent: 'center', opacity: window_(frame, start, end)}}>
    <div style={{background: 'rgba(10,38,49,.82)', color: '#FFF', borderRadius: 32, padding: '22px 34px', fontSize: 46, lineHeight: '60px', fontWeight: 500, textAlign: 'center'}}>
      <Words frame={frame} start={start + 6} text={text} gap={3} />
    </div>
  </div>
);

// Cards drop in one by one, then get pulled into the widget
const Pile = ({frame, fps, collapse, top, gap, left, centerY, step}) =>
  NOTIFS.map((n, i) => {
    const drop = spring({frame: frame - i * step, fps, config: {damping: 200}, durationInFrames: 14});
    const pull = spring({frame: frame - collapse - i, fps, config: {damping: 200}, durationInFrames: 20});
    const y = top + i * gap;
    return (
      <Notif key={i} data={n} style={{
        left,
        top: y + (centerY - 75 - y) * pull,
        opacity: Math.min(1, drop * 2) * (1 - fade(pull, 0.6, 1)),
        transform: `translateY(${(1 - drop) * -120}px) scale(${1 - pull * 0.5})`,
      }} />
    );
  });

export const Promo = () => {
  const frame = useCurrentFrame();
  const {fps} = useVideoConfig();
  const arrive = spring({frame: frame - 100, fps, config: {damping: 200}, durationInFrames: 22});
  const short = spring({frame: frame - 330, fps, config: {damping: 200}, durationInFrames: 20});
  const TAP = 480;
  const end = spring({frame: frame - 575, fps, config: {damping: 200}, durationInFrames: 22});
  const count = Math.round(interpolate(frame, [0, 45], [1, 47], clamp));

  return (
    <AbsoluteFill style={{fontFamily, color: '#000'}}>
      <Background />

      <Audio src={staticFile('sfx.wav')} />

      <Caption frame={frame} start={-20} end={95} text={`${count} notifications.`} />
      <Caption frame={frame} start={102} end={268} text="Now it's one widget." />
      <Caption frame={frame} start={272} end={418} text="Long messages,|made short." />
      <Caption frame={frame} start={422} end={488} text="Seen it all?" />
      <Caption frame={frame} start={488} end={572} text="Caught up.|Nothing deleted." />

      <Subtitle frame={frame} start={135} end={268} text="Messages, work, money and|deliveries, sorted for you." />
      <Subtitle frame={frame} start={350} end={418} text="Shortened right on your phone." />
      <Subtitle frame={frame} start={426} end={486} text="Tap Caught up." />
      <Subtitle frame={frame} start={500} end={572} text="All 47 are still saved." />

      {frame < 135 && <Pile frame={frame} fps={fps} collapse={90} top={440} gap={132} left={90} centerY={1000} step={4} />}

      {frame >= 100 && frame < 270 && (
        <Widget style={{position: 'absolute', left: 90, top: 700, opacity: arrive * (1 - fade(frame, 260, 270)), transform: `scale(${0.8 + arrive * 0.2})`}} />
      )}

      {frame >= 270 && frame < 420 && (
        <div style={{opacity: window_(frame, 270, 420)}}>
          <Notif data={NOTIFS[1]} style={{left: 90, top: 720}} />
          <div style={{position: 'absolute', left: 0, right: 0, top: 900, textAlign: 'center', color: '#FFF', fontSize: 80, opacity: short}}>↓</div>
          <div style={{position: 'absolute', left: 90, width: 900, boxSizing: 'border-box', top: 1030, padding: '44px 40px', borderRadius: 48, background: '#FFF', textAlign: 'center', opacity: short, transform: `translateY(${(1 - short) * -90}px)`}}>
            <div style={{fontSize: 38, color: GREY}}>GCash</div>
            <div style={{fontSize: 70, fontWeight: 700, letterSpacing: -1}}>+₱2,500 from Josh</div>
          </div>
        </div>
      )}

      {frame >= 420 && frame < 575 && (
        <div style={{opacity: window_(frame, 420, 575)}}>
          <Widget caughtUp={frame >= TAP + 4} press={pressAt(frame, TAP)} style={{position: 'absolute', left: 90, top: 700}} />
          <Finger frame={frame} at={TAP} x={840} y={782} />
        </div>
      )}

      {frame >= 570 && (
        <AbsoluteFill style={{alignItems: 'center', justifyContent: 'center', color: '#FFF', textAlign: 'center', opacity: end, transform: `translateY(${(1 - end) * 40}px)`}}>
          <svg width="230" height="230" viewBox="18 18 72 72" style={{borderRadius: 54, background: '#1B3B6F'}}>
            <rect x="26" y="36" width="56" height="12" rx="4" fill="#FFF" />
            <rect x="26" y="52" width="42" height="12" rx="4" fill="#D3E4FF" />
            <circle cx="74" cy="58" r="6" fill="#A8C7FA" />
            <rect x="26" y="68" width="32" height="10" rx="4" fill="#D3E4FF" />
          </svg>
          <div style={{fontSize: 130, fontWeight: 700, letterSpacing: -4, marginTop: 40}}>NotiGlance</div>
          <div style={{fontSize: 56, lineHeight: '80px', marginTop: 40}}>Free. Open source.<br />No internet permission.</div>
          <div style={{fontSize: 44, marginTop: 90, padding: '26px 44px', borderRadius: 60, background: '#FFF', color: '#12485C', fontWeight: 500}}>
            github.com/Ramenagii/notiglance
          </div>
          <div style={{fontSize: 34, marginTop: 36, opacity: 0.85}}>For Android 8 and newer</div>
        </AbsoluteFill>
      )}
    </AbsoluteFill>
  );
};

export const Demo = () => {
  const frame = useCurrentFrame();
  const {fps} = useVideoConfig();
  const arrive = spring({frame: frame - 48, fps, config: {damping: 200}, durationInFrames: 20});
  const TAP = 130;
  return (
    <AbsoluteFill style={{fontFamily, color: '#000', background: '#1F6F8B'}}>
      {frame < 85 && <Pile frame={frame + 20} fps={fps} collapse={60} top={-40} gap={82} left={30} centerY={400} step={3} />}
      {frame >= 48 && (
        <Widget caughtUp={frame >= TAP + 4} press={pressAt(frame, TAP)} style={{position: 'absolute', left: 30, top: 90, opacity: arrive, transform: `scale(${0.8 + arrive * 0.2})`}} />
      )}
      <Finger frame={frame} at={TAP} x={780} y={172} />
    </AbsoluteFill>
  );
};
