Pod::Spec.new do |s|
  s.name = 'ReveilAlarm'
  s.version = '0.1.0'
  s.summary = 'Alarmes natives du Radio Réveil'
  s.license = 'MIT'
  s.homepage = 'https://minebeatstudios.com/reveil'
  s.author = 'Minebeat Studios'
  s.source = { :git => 'https://github.com/HamedKM/minebeatstudios.git', :tag => s.version.to_s }
  s.source_files = 'ios/Sources/**/*.{swift,h,m}'
  s.resources = ['ios/Sources/**/*.wav']
  s.ios.deployment_target = '14.0'
  s.dependency 'Capacitor'
  s.swift_version = '5.9'
end
