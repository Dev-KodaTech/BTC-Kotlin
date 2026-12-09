import SwiftUI

// Ponto de entrada do aplicativo: toda a interface vem do framework Kotlin BitcoinsApp
// (specs/002-ios-app/plan.md, Constitution Check V).
@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                .ignoresSafeArea()
        }
    }
}
