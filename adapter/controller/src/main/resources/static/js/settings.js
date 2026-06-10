class SettingsManager {
    constructor() {
        this.initializeEventHandlers();
    }

    initializeEventHandlers() {
        $(document)
            .on('click', '.dropdown-toggle', this.handleDropdownToggle)
            .on('click', '.category-menu .dropdown-item', this.handleCategorySelect)
            .on('click', '.dub-menu .dropdown-item', this.handleDubSelect)
            .on('click', this.handleOutsideClick);

        $('#torrent-form').on('change', 'input[type="checkbox"]', this.handleCheckboxChange);
    }

    handleCheckboxChange = (e) => {
        const checkbox = e.target;
        const index = checkbox.id;

        if (checkbox.checked) {
            this.addTorrentForm(index);
        } else {
            $(`#torrent${index}`).remove();
        }
    }

    handleDropdownToggle = (e) => {
        const $toggle = $(e.target);
        const $menu = $toggle.siblings('.dropdown-menu');
        $menu.toggle();
        e.stopPropagation();
    }

    handleCategorySelect = (e) => {
        const $item = $(e.target);
        const $menu = $item.closest('.category-menu');
        const index = $menu.attr('data-index');
        const type = $item.data('type');

        this.updateCategorySelection($item, index);
        this.toggleSeasonFields(type, index);
        this.adjustDropdownWidth($menu, index);
    }

    handleDubSelect = (e) => {
        const $item = $(e.target);
        if ($item.find('.new-dub-input').length) return;

        const $menu = $item.closest('.dub-menu');
        const index = $menu.attr('data-index');

        $item.toggleClass('selected active');
        this.updateDubSelection(index);
    }

    handleOutsideClick = (e) => {
        if (!$(e.target).closest('.dropdown-menu, .dropdown-toggle').length) {
            $('.dropdown-menu').hide();
        }
    }

    // Вспомогательные методы
    addTorrentForm(index) {
        const template = $('#torrentBlockTemplate').html();
        const $newBlock = $(template)
            .attr('id', `torrent${index}`)
            .find('[id]').each(function() {
                this.id = this.id.replace('-1', `-${index}`);
            }).end();

        $('#torrentBlock' + index).append($newBlock);
        this.initializeNewBlock($newBlock, index);
    }

    initializeNewBlock($block, index) {
        $block.find('.category-menu, .dub-menu').attr('data-index', index);
        this.adjustDropdownWidth($block.find('.category-menu'), index);
    }

    updateCategorySelection($item, index) {
        $item.addClass('active').siblings().removeClass('active');
        $(`#button-category-text${index}`).text($item.text());
        $(`#mediaList${index}\\.category`).val($item.data('value'));
    }

    toggleSeasonFields(type, index) {
        const seasonField = $(`#season-number${index}`);
        const episodeField = $(`#episode-number${index}`);

        type === 'MOVIES'
            ? seasonField.add(episodeField).hide()
            : seasonField.add(episodeField).show();
    }

    updateDubSelection(index) {
        const selectedDubs = $(`#dubs${index} .selected`).map((i, el) => $(el).text()).get();
        const $dubText = $(`#button-dub-text${index}`);

        selectedDubs.length > 3
            ? $dubText.text(`${selectedDubs.length} selected`)
            : $dubText.text(selectedDubs.join(', ') || 'Choose dub');
    }

    adjustDropdownWidth($menu, index) {
        const width = $menu.width();
        $(`#button-category-text${index}`).closest('.dropdown-toggle').css('min-width', width);
    }
}

// Инициализация при загрузке
document.addEventListener('DOMContentLoaded', () => {
    new SettingsManager();
});