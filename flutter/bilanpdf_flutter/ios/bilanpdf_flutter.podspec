Pod::Spec.new do |s|
  s.name             = 'bilanpdf_flutter'
  s.version          = '0.0.1'
  s.summary          = 'BilanPDF Flutter platform view.'
  s.description      = <<-DESC
Flutter platform view for BilanPDF. The iOS implementation uses PDFKit and
is experimental: it was written without a macOS/Xcode environment to build it.
                       DESC
  s.homepage         = 'https://github.com/bilandesign/bilanpdf-sdk'
  s.license          = { :file => '../LICENSE' }
  s.author           = { 'BilanDesign' => 'https://github.com/bilandesign' }
  s.source           = { :path => '.' }
  s.source_files     = 'Classes/**/*'
  s.dependency 'Flutter'
  s.framework        = 'PDFKit'
  s.platform         = :ios, '13.0'
  s.swift_version    = '5.0'
  s.pod_target_xcconfig = { 'DEFINES_MODULE' => 'YES' }
end
