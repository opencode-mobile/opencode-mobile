import Foundation
import Testing
@testable import OpenCode_Mobile

/// Favorites edits never choose a model or close the sheet (#1278).
@MainActor
struct ModelPickerFavoritesEditorTests {
    @Test func rowTap_choosesOnlyWhenNotEditingAndNoRowIsOpen() {
        let editor = ModelPickerFavoritesEditor()
        #expect(editor.rowTapChoosesModel())

        editor.setRevealed(true, id: "a")
        // A tap while a row is open only closes it.
        #expect(!editor.rowTapChoosesModel())
        #expect(editor.revealedID == nil)
        #expect(editor.rowTapChoosesModel())

        editor.toggleEditing()
        #expect(!editor.rowTapChoosesModel())
    }

    @Test func oneRowOpenAtATime_andClosingAnotherRowKeepsIt() {
        let editor = ModelPickerFavoritesEditor()
        editor.setRevealed(true, id: "a")
        editor.setRevealed(true, id: "b")
        #expect(editor.revealedID == "b")
        editor.setRevealed(false, id: "a")
        #expect(editor.revealedID == "b")
        editor.setRevealed(false, id: "b")
        #expect(editor.revealedID == nil)
    }

    @Test func editingAndEnd_closeTheOpenRow() {
        let editor = ModelPickerFavoritesEditor()
        editor.setRevealed(true, id: "a")
        editor.toggleEditing()
        #expect(editor.isEditing)
        #expect(editor.revealedID == nil)

        editor.setRevealed(true, id: "a")
        editor.end()
        #expect(!editor.isEditing)
        #expect(editor.revealedID == nil)
    }
}
