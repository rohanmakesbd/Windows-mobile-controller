//! Sound both ways: the PC's speakers to the phone, and the phone's microphone to the PC.

use std::collections::VecDeque;
use std::sync::{Arc, Mutex};
use tokio::sync::Notify;

/// Pieces of PC sound waiting to be sent. A slow link drops the oldest, so delay cannot grow.
const MAX_CHUNKS: usize = 8;

/// `(sample rate, channels, base64 PCM)`
pub type Chunk = (u32, u16, String);

#[derive(Debug, Default)]
pub struct SoundQueue {
    chunks: Mutex<VecDeque<Chunk>>,
    pub ready: Arc<Notify>,
}

impl SoundQueue {
    pub fn push(&self, chunk: Chunk) {
        let mut q = self.chunks.lock().unwrap();
        if q.len() >= MAX_CHUNKS {
            q.pop_front();
        }
        q.push_back(chunk);
        self.ready.notify_one();
    }

    pub fn take(&self) -> Vec<Chunk> {
        self.chunks.lock().unwrap().drain(..).collect()
    }
}

#[cfg(windows)]
mod imp {
    use super::*;
    use base64::engine::general_purpose::STANDARD;
    use base64::Engine;
    use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
    use std::sync::mpsc;

    const MIC_RATE: f64 = 16_000.0;

    /// A cpal stream cannot move between threads, so it lives on its own one
    /// until this handle is dropped.
    pub struct Running(#[allow(dead_code)] mpsc::Sender<()>);

    fn run(build: impl FnOnce() -> Option<cpal::Stream> + Send + 'static) -> Option<Running> {
        let (stop, stopped) = mpsc::channel::<()>();
        let (ok, started) = mpsc::channel();
        std::thread::spawn(move || {
            let stream = build().filter(|s| s.play().is_ok());
            let _ = ok.send(stream.is_some());
            // Returns once the handle (the sender) is dropped.
            let _ = stopped.recv();
            drop(stream);
        });
        started.recv().ok()?.then_some(Running(stop))
    }

    /// Records what the PC is playing (WASAPI loopback).
    pub fn capture(queue: Arc<SoundQueue>) -> Option<Running> {
        run(move || {
            let device = cpal::default_host().default_output_device()?;
            let config = device.default_output_config().ok()?;
            if config.sample_format() != cpal::SampleFormat::F32 {
                return None;
            }
            let (rate, inputs) = (config.sample_rate().0, config.channels() as usize);
            let outputs = inputs.min(2);
            // 40 ms per message.
            let size = rate as usize / 25 * outputs * 2;
            let mut pcm = Vec::with_capacity(size);
            device
                .build_input_stream(
                    &config.config(),
                    move |data: &[f32], _: &cpal::InputCallbackInfo| {
                        for frame in data.chunks_exact(inputs) {
                            for s in &frame[..outputs] {
                                let v = (s.clamp(-1.0, 1.0) * i16::MAX as f32) as i16;
                                pcm.extend_from_slice(&v.to_le_bytes());
                            }
                            if pcm.len() >= size {
                                queue.push((rate, outputs as u16, STANDARD.encode(&pcm)));
                                pcm.clear();
                            }
                        }
                    },
                    |_| {},
                    None,
                )
                .ok()
        })
    }

    pub struct Player {
        samples: Arc<Mutex<VecDeque<f32>>>,
        rate: f64,
        _running: Running,
    }

    impl Player {
        /// Plays into VB-CABLE when installed (meeting apps then see it as a
        /// microphone), otherwise into the normal speakers.
        pub fn new() -> Option<Player> {
            let host = cpal::default_host();
            let cable = host.output_devices().ok().and_then(|mut all| {
                all.find(|d| d.name().is_ok_and(|n| n.contains("CABLE Input")))
            });
            let device = cable.or_else(|| host.default_output_device())?;
            let config = device.default_output_config().ok()?;
            if config.sample_format() != cpal::SampleFormat::F32 {
                return None;
            }
            let rate = config.sample_rate().0 as f64;
            let channels = config.channels() as usize;
            let samples = Arc::new(Mutex::new(VecDeque::<f32>::new()));
            let source = samples.clone();
            let running = run(move || {
                device
                    .build_output_stream(
                        &config.config(),
                        move |out: &mut [f32], _: &cpal::OutputCallbackInfo| {
                            let mut q = source.lock().unwrap();
                            for frame in out.chunks_mut(channels) {
                                frame.fill(q.pop_front().unwrap_or(0.0));
                            }
                        },
                        |_| {},
                        None,
                    )
                    .ok()
            })?;
            Some(Player {
                samples,
                rate,
                _running: running,
            })
        }

        pub fn play(&mut self, base64_pcm: &str) {
            let Ok(bytes) = STANDARD.decode(base64_pcm) else {
                return;
            };
            let input: Vec<f32> = bytes
                .chunks(2)
                // A stray last byte is not a whole sample.
                .filter_map(|b| <[u8; 2]>::try_from(b).ok())
                .map(|b| i16::from_le_bytes(b) as f32 / 32768.0)
                .collect();
            let count = (input.len() as f64 * self.rate / MIC_RATE) as usize;
            let mut q = self.samples.lock().unwrap();
            // More than 300 ms behind: start fresh.
            if q.len() > (self.rate * 0.3) as usize {
                q.clear();
            }
            for i in 0..count {
                let at = (i as f64 * MIC_RATE / self.rate) as usize;
                q.push_back(input[at.min(input.len() - 1)]);
            }
        }
    }
}

#[cfg(not(windows))]
mod imp {
    use super::*;

    pub struct Running;

    pub fn capture(_queue: Arc<SoundQueue>) -> Option<Running> {
        None
    }

    pub struct Player;

    impl Player {
        pub fn new() -> Option<Player> {
            None
        }

        pub fn play(&mut self, _base64_pcm: &str) {}
    }
}

pub use imp::{capture, Player, Running};

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_slow_link_keeps_only_the_newest_sound() {
        let q = SoundQueue::default();
        for i in 0..MAX_CHUNKS + 3 {
            q.push((48_000, 2, i.to_string()));
        }
        let taken = q.take();
        assert_eq!(taken.len(), MAX_CHUNKS);
        assert_eq!(taken[0].2, "3");
        assert!(q.take().is_empty());
    }
}
