    function add(divId) {
        // Select and clone the template
        let template = $('#' + divId + 'Template > div').clone();

        // Find the highest current index in the category block
        let maxIndex = -1;
        let lastHiddenValue = 0;
        $('#' + divId + ' > div').each(function() {
            let currentId = $(this).attr('id');
            let currentIndex = parseInt(currentId.match(/\d+/)[0]);
            if (currentIndex > maxIndex) {
                maxIndex = currentIndex;
                // Get the hidden input value of the last element
                lastHiddenValue = parseInt($(this).find('input[type="hidden"]').val());
            }
        });

        // New index will be maxIndex + 1
        let newIndex = maxIndex + 1;

        // Update cloned template with the new index
        updateElementIndices(template, newIndex);

        // Set the hidden input value to lastHiddenValue + 1
        template.find('input[type="hidden"]').val(lastHiddenValue + 1);

        // Append the updated template to the category block
        $('#' + divId).append(template);
    }

    function remove(button, divId) {
        // Identify the element to remove by using the closest ancestor 'div'
        let block = $('#' + divId);
        let elementToRemove = $(button).closest('div');
        let indexToRemove = parseInt(elementToRemove.attr('id').match(/\d+/)[0]);

        // Remove the element
        elementToRemove.remove();

        // Update indices and hidden input values for all subsequent elements
        block.children('div').each(function() {
            let currentId = $(this).attr('id');
            let currentIndex = parseInt(currentId.match(/\d+/)[0]);

            if (currentIndex > indexToRemove) {
                // Update element index
                updateElementIndices($(this), currentIndex - 1);

                // Update hidden input value
                let hiddenInput = $(this).find('input[type="hidden"]');
                hiddenInput.val(parseInt(hiddenInput.val()) - 1);
            }
        });
    }

    function updateElementIndices(element, newIndex) {
        // Update IDs and names to the new index
        element.attr('id', element.attr('id').replace(/-?\d+/, newIndex));
        element.find('[id]').each(function() {
            let currentId = $(this).attr('id');
            let currentName = $(this).attr('name');
            $(this).attr('id', currentId.replace(/-?\d+/, newIndex));
            if (currentName) {
                $(this).attr('name', currentName.replace(/-?\d+/, newIndex));
            }
        });
    }