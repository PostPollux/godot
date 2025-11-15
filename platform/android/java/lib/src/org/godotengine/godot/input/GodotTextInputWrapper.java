/**************************************************************************/
/*  GodotTextInputWrapper.java                                            */
/**************************************************************************/
/*                         This file is part of:                          */
/*                             GODOT ENGINE                               */
/*                        https://godotengine.org                         */
/**************************************************************************/
/* Copyright (c) 2014-present Godot Engine contributors (see AUTHORS.md). */
/* Copyright (c) 2007-2014 Juan Linietsky, Ariel Manzur.                  */
/*                                                                        */
/* Permission is hereby granted, free of charge, to any person obtaining  */
/* a copy of this software and associated documentation files (the        */
/* "Software"), to deal in the Software without restriction, including    */
/* without limitation the rights to use, copy, modify, merge, publish,    */
/* distribute, sublicense, and/or sell copies of the Software, and to     */
/* permit persons to whom the Software is furnished to do so, subject to  */
/* the following conditions:                                              */
/*                                                                        */
/* The above copyright notice and this permission notice shall be         */
/* included in all copies or substantial portions of the Software.        */
/*                                                                        */
/* THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,        */
/* EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF     */
/* MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. */
/* IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY   */
/* CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT,   */
/* TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE      */
/* SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.                 */
/**************************************************************************/

package org.godotengine.godot.input;

import org.godotengine.godot.*;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import android.widget.TextView.OnEditorActionListener;

public class GodotTextInputWrapper implements TextWatcher, OnEditorActionListener {
	// ===========================================================
	// Constants
	// ===========================================================
	private static final String TAG = GodotTextInputWrapper.class.getSimpleName();
	// Threshold to detect paste operations - if more characters are inserted at once,
	// treat it as a bulk operation (paste) rather than individual key events
	private static final int BULK_INSERT_THRESHOLD = 5;

	// ===========================================================
	// Fields
	// ===========================================================
	private final GodotRenderView mRenderView;
	private final GodotEditText mEdit;
	private String mOriginText;
	private boolean mHasSelection;

	// ===========================================================
	// Constructors
	// ===========================================================

	public GodotTextInputWrapper(final GodotRenderView view, final GodotEditText edit) {
		mRenderView = view;
		mEdit = edit;
	}

	// ===========================================================
	// Getter & Setter
	// ===========================================================

	private boolean isFullScreenEdit() {
		final TextView textField = mEdit;
		final InputMethodManager imm = (InputMethodManager)textField.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
		return imm.isFullscreenMode();
	}

	public void setOriginText(final String originText) {
		mOriginText = originText;
	}

	public void setSelection(boolean selection) {
		mHasSelection = selection;
	}

	// ===========================================================
	// Methods for/from SuperClass/Interfaces
	// ===========================================================

	@Override
	public void afterTextChanged(final Editable s) {
	}

	@Override
	public void beforeTextChanged(final CharSequence pCharSequence, final int start, final int count, final int after) {
		// Only send delete events if we're not doing a bulk insert
		// (bulk insert handles selection deletion automatically)
		if (after > BULK_INSERT_THRESHOLD) {
			// Bulk operation detected, skip individual delete events
			return;
		}

		for (int i = 0; i < count; ++i) {
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_DEL, 0, 0, true, false);
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_DEL, 0, 0, false, false);

			if (mHasSelection) {
				mHasSelection = false;
				break;
			}
		}
	}

	@Override
	public void onTextChanged(final CharSequence pCharSequence, final int start, final int before, final int count) {
		// Detect bulk insert operations (like paste from clipboard)
		// If many characters are inserted at once, use the bulk insert method
		if (count > BULK_INSERT_THRESHOLD) {
			// Extract the inserted text
			String insertedText = pCharSequence.subSequence(start, start + count).toString();

			// Get the clipboard manager
			ClipboardManager clipboard = (ClipboardManager)mEdit.getContext().getSystemService(Context.CLIPBOARD_SERVICE);

			// Check current clipboard content
	        ClipData currentClip = clipboard.getPrimaryClip();
	        String currentText = "";
	        if (currentClip != null && currentClip.getItemCount() > 0) {
	            CharSequence clipText = currentClip.getItemAt(0).getText();
	            if (clipText != null) {
	                currentText = clipText.toString();
	            }
	        }

	        // Only update clipboard if the inserted text is different
	        if (!currentText.equals(insertedText)) {
	            // Put the text in the clipboard
	            ClipData clip = ClipData.newPlainText("Godot Paste", insertedText);
	            clipboard.setPrimaryClip(clip);
	        }

			// Simulate Ctrl+V to trigger Godot's internal paste
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_CTRL_LEFT, 0, 0, true, false);
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_V, 'v', 'v', true, false);
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_V, 'v', 'v', false, false);
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_CTRL_LEFT, 0, 0, false, false);
			return;
		}

		// For small amounts of text (normal typing), use individual key events
		final int[] newChars = new int[count];
		for (int i = start; i < start + count; ++i) {
			newChars[i - start] = pCharSequence.charAt(i);
		}
		for (int i = 0; i < count; ++i) {
			final int character = newChars[i];
			if ((character == '\n') && !(mEdit.getKeyboardType() == GodotEditText.VirtualKeyboardType.KEYBOARD_TYPE_MULTILINE)) {
				// Return keys are handled through action events
				continue;
			}
			mRenderView.getInputHandler().handleKeyEvent(0, character, 0, true, false);
			mRenderView.getInputHandler().handleKeyEvent(0, character, 0, false, false);
		}
	}

	@Override
	public boolean onEditorAction(final TextView pTextView, final int pActionID, final KeyEvent pKeyEvent) {
		if (mEdit == pTextView && isFullScreenEdit() && pKeyEvent != null) {
			final String characters = pKeyEvent.getCharacters();
			if (characters != null) {
				for (int i = 0; i < characters.length(); i++) {
					final int character = characters.codePointAt(i);
					mRenderView.getInputHandler().handleKeyEvent(0, character, 0, true, false);
					mRenderView.getInputHandler().handleKeyEvent(0, character, 0, false, false);
				}
			}
		}

		if (pActionID == EditorInfo.IME_ACTION_DONE) {
			// Enter key has been pressed
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_ENTER, 0, 0, true, false);
			mRenderView.getInputHandler().handleKeyEvent(KeyEvent.KEYCODE_ENTER, 0, 0, false, false);
			mRenderView.getView().requestFocus();
			return true;
		}
		return false;
	}

	// ===========================================================
	// Methods
	// ===========================================================

	// ===========================================================
	// Inner and Anonymous Classes
	// ===========================================================
}
