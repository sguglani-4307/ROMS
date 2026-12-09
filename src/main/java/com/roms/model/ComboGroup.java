package com.roms.model;

/*
 * Represents a group of choices within a combo meal, such Main, Side or Drink
 */

import java.util.ArrayList;
import java.util.List;

public class ComboGroup {
    private int groupId;
    private String name;
    private final List<ComboChoice> choices;

    // Create a new combo group with a temporary ID.
    public ComboGroup(String name) {
        this(TemporaryIds.next(), name);
    }

    // Constructor also used to reconstruct existing combo groups.
    public ComboGroup(int groupId, String name) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be blank");
        }

        if (groupId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.groupId = groupId;
        this.name = name;
        this.choices = new ArrayList<>();
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (groupId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.groupId = generatedId;
    }

    public int getGroupId() {
        return groupId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be blank");
        }

        this.name = name;
    }

    public List<ComboChoice> getChoices() {
        return List.copyOf(choices);
    }

    public void addChoice(ComboChoice choice) {

        // Ensure that a combo choice has been provided.
        if (choice == null) {
            throw new IllegalArgumentException("Combo choice cannot be null");
        }

        // Prevent two choices from having the same choice ID.
        for (ComboChoice existingChoice : choices) {
            if (existingChoice.getChoiceId() == choice.getChoiceId()) {
                return;
            }
        }

        // Prevent the same menu item from being added
        // as another choice within this combo group.
        if (containsMenuItem(choice.getMenuItem().getMenuItemId())) {
            throw new IllegalArgumentException("Menu item already exists in this combo group");
        }

        // Add the new choice after all checks have passed.
        choices.add(choice);
    }

    // Check whether a particular menu item has already
    // been added as a choice in this combo group.
    private boolean containsMenuItem(int menuItemId) {

        // Go through all choices belonging to this group.
        for (ComboChoice choice : choices) {

            // Return true if a choice references the
            // menu item we are searching for.
            if (choice.getMenuItem().getMenuItemId() == menuItemId) {
                return true;
            }
        }

        // The menu item does not exist in this group.
        return false;
    }


    public void removeChoice(int choiceId) {
        choices.removeIf(choice ->
                choice.getChoiceId() == choiceId);
    }
    /*
     First compares choiceId of the choice being removed with the
     existing choices and remove it if a match is found
    */
}
